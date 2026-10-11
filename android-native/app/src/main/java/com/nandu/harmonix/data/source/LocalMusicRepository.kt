package com.nandu.harmonix.data.source

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.nandu.harmonix.data.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device music. Ports `LocalMusicNotifier` (`local_music_provider.dart`) +
 * `LocalAudioService`, but scans via Android's [MediaStore] rather than manual file
 * picking + ID3 parsing — the platform indexer already exposes title/artist/album/
 * duration/album-art for every audio file the user has, which is faster and more
 * reliable than re-parsing tags by hand.
 *
 * A scanned song becomes a [Track] with:
 *  - `source = "local"`,
 *  - `id = "local_<mediaStoreId>"` (stable across rescans, unlike Flutter's path hash),
 *  - `streamUrl` = the content:// URI (Media3 plays it directly; see
 *    [com.nandu.harmonix.playback.PlaybackManager.resolveStreamUrl]),
 *  - `imageUrl` = the album-art content URI when MediaStore has one.
 *
 * Tracks are held in memory only (re-derived from MediaStore on each [scan]); there is no
 * SharedPreferences cache because the platform index is the source of truth. Requires
 * READ_MEDIA_AUDIO (API 33+) / READ_EXTERNAL_STORAGE (≤32); [scan] no-ops without it.
 */
@Singleton
class LocalMusicRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val artworkEnricher: ArtworkEnricher,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /** Query MediaStore for on-device audio, sorted by title. Safe to call repeatedly. */
    fun scan() {
        // Atomically claim the scan slot BEFORE launching, so two quick calls can't both
        // pass a plain `if (_isScanning.value) return` and start concurrent scans.
        if (!_isScanning.compareAndSet(expect = false, update = true)) return
        scope.launch {
            try {
                runCatching { _tracks.value = queryMediaStore() }
            } finally {
                _isScanning.value = false
            }
            enrichMissingArtwork()
        }
    }

    /**
     * Background pass: for local tracks whose MediaStore album-art URI resolves to nothing,
     * fetch an HD cover online. Ports `autoEnrichMissingMetadata` (art half). Updates each
     * track in place as its cover arrives so the list fills progressively.
     */
    private fun enrichMissingArtwork() {
        scope.launch {
            for (t in _tracks.value) {
                val uri = t.imageUrl
                // Skip only when the MediaStore album-art URI actually resolves to bytes.
                if (!uri.isNullOrEmpty() && albumArtResolves(uri)) continue
                val art = runCatching { artworkEnricher.fetchArtwork(t.title, t.artist) }.getOrNull()
                if (!art.isNullOrEmpty()) {
                    _tracks.update { list -> list.map { if (it.id == t.id) it.copy(imageUrl = art) else it } }
                }
            }
        }
    }

    /** True if [uri] (an album-art content URI) opens — i.e. the album actually has embedded art. */
    private fun albumArtResolves(uri: String): Boolean = runCatching {
        context.contentResolver.openAssetFileDescriptor(android.net.Uri.parse(uri), "r")?.use { true } ?: false
    }.getOrDefault(false)

    /** Drop a single local track from the in-memory list. Ports `removeTrack`. */
    fun removeTrack(trackId: String) {
        _tracks.value = _tracks.value.filterNot { it.id == trackId }
    }

    /** Clear the in-memory list. Ports `clearAllLocalTracks`. A rescan repopulates it. */
    fun clearAll() {
        _tracks.value = emptyList()
    }

    private suspend fun queryMediaStore(): List<Track> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val artBase = android.net.Uri.parse("content://media/external/audio/albumart")
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.YEAR,
        )
        // Only real music (exclude ringtones/notifications/alarms), matching a media app.
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val result = ArrayList<Track>()
        context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val yearCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)

            while (c.moveToNext()) {
                val mediaId = c.getLong(idCol)
                val contentUri = ContentUris.withAppendedId(collection, mediaId)
                val albumId = c.getLong(albumIdCol)
                val artUri = ContentUris.withAppendedId(artBase, albumId).toString()
                val rawArtist = c.getString(artistCol)
                val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                val year = c.getInt(yearCol).takeIf { it > 0 }?.toString()

                result.add(
                    Track(
                        id = "local_$mediaId",
                        title = c.getString(titleCol) ?: "Unknown",
                        artist = artist,
                        album = c.getString(albumCol),
                        imageUrl = artUri,
                        streamUrl = contentUri.toString(),
                        source = Track.SOURCE_LOCAL,
                        durationMs = c.getLong(durationCol).takeIf { it > 0 },
                        year = year,
                    ),
                )
            }
        }
        result
    }
}
