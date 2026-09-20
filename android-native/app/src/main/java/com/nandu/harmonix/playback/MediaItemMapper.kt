package com.nandu.harmonix.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.nandu.harmonix.data.model.Track

/**
 * Builds a Media3 [MediaItem] from a [Track]. Ported from `Track.toMediaItem()` in
 * `lib/models/track.dart`: title/artist/album go into [MediaMetadata]; artwork comes
 * from [Track.imageUrl] (only http/file URIs, matching the Dart guard); the origin
 * [Track.source] rides along in the metadata extras so consumers can identify it.
 *
 * The queue/source-of-truth lives in [PlaybackManager] as `List<Track>`, so a MediaItem
 * is only ever used for the currently-loaded item (playback + lock-screen display).
 */
object MediaItemMapper {

    const val EXTRA_SOURCE = "harmonix.source"
    const val EXTRA_TRACK_ID = "harmonix.trackId"

    /**
     * @param resolvedUri the playable http(s)/file stream URL. Falls back to
     *   [Track.streamUrl] when null (e.g. a track that already carries a stream).
     */
    fun toMediaItem(track: Track, resolvedUri: String?): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_SOURCE, track.source)
            putString(EXTRA_TRACK_ID, track.id)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setExtras(extras)
            .apply {
                val art = track.imageUrl
                if (!art.isNullOrEmpty() && (art.startsWith("http") || art.startsWith("file"))) {
                    setArtworkUri(Uri.parse(art))
                }
            }
            .build()

        val uri = resolvedUri ?: track.streamUrl
        return MediaItem.Builder()
            // Unique per (source,id) so MediaSession/notification state stays coherent.
            .setMediaId("${track.source}:${track.id}")
            .setMediaMetadata(metadata)
            .apply { if (!uri.isNullOrEmpty()) setUri(uri) }
            .build()
    }
}
