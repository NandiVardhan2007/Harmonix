package com.nandu.harmonix.data.source

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.data.model.PlaylistFolder
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.settings.SettingsState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Liked songs + custom playlists, persisted locally. Singleton source of truth that
 * outlives every ViewModel (mirrors the app-global Flutter `libraryProvider`).
 *
 * Direct port of `LibraryNotifier` in `lib/providers/library_provider.dart`:
 * - Liked list is newest-first; toggleLike prepends.
 * - isLiked / toggle match on **(id, source)** — NOT streamUrl (looser than Track.equals).
 * - Playlist add-track dedups on **id only**; remove-track filters on id.
 * - No rename, no per-playlist reorder (parity — those never existed).
 *
 * Storage: SharedPreferences, each collection a single JSON array string via
 * kotlinx.serialization. Keys are kept identical to the Flutter app for readability.
 * The like→auto-download-on-Wi-Fi side effect is deferred to Stage 7 (downloads).
 */
@Singleton
class LibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    settingsRepository: SettingsRepository,
    // Provider breaks any construction-order coupling with the download graph.
    private val downloadsProvider: Provider<DownloadRepository>,
) {
    private val prefs = context.getSharedPreferences("harmonix_library", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Volatile
    private var settings: SettingsState = SettingsState()

    init {
        scope.launch { settingsRepository.settings.collect { settings = it } }
    }

    private val _liked = MutableStateFlow<List<Track>>(emptyList())
    val liked: StateFlow<List<Track>> = _liked.asStateFlow()

    private val _playlists = MutableStateFlow<List<CustomPlaylist>>(emptyList())
    val playlists: StateFlow<List<CustomPlaylist>> = _playlists.asStateFlow()

    private val _folders = MutableStateFlow<List<PlaylistFolder>>(emptyList())
    val folders: StateFlow<List<PlaylistFolder>> = _folders.asStateFlow()

    init {
        load()
    }

    private fun load() {
        runCatching {
            prefs.getString(KEY_LIKED, null)?.let { raw ->
                _liked.value = json.decodeFromString(ListSerializer(Track.serializer()), raw)
            }
        }
        runCatching {
            prefs.getString(KEY_PLAYLISTS, null)?.let { raw ->
                _playlists.value = json.decodeFromString(ListSerializer(CustomPlaylist.serializer()), raw)
            }
        }
        runCatching {
            prefs.getString(KEY_FOLDERS, null)?.let { raw ->
                _folders.value = json.decodeFromString(ListSerializer(PlaylistFolder.serializer()), raw)
            }
        }
    }

    private fun saveLiked() {
        val snapshot = _liked.value
        scope.launch(Dispatchers.IO) {
            runCatching {
                val encoded = json.encodeToString(ListSerializer(Track.serializer()), snapshot)
                prefs.edit().putString(KEY_LIKED, encoded).commit()
            }
        }
    }

    private fun savePlaylists() {
        val snapshot = _playlists.value
        scope.launch(Dispatchers.IO) {
            runCatching {
                val encoded = json.encodeToString(ListSerializer(CustomPlaylist.serializer()), snapshot)
                prefs.edit().putString(KEY_PLAYLISTS, encoded).commit()
            }
        }
    }

    private fun saveFolders() {
        val snapshot = _folders.value
        scope.launch(Dispatchers.IO) {
            runCatching {
                val encoded = json.encodeToString(ListSerializer(PlaylistFolder.serializer()), snapshot)
                prefs.edit().putString(KEY_FOLDERS, encoded).commit()
            }
        }
    }

    // ---- Liked ---------------------------------------------------------------------

    /** Match on (id, source) — the Flutter `isLiked` rule. */
    fun isLiked(t: Track): Boolean = _liked.value.any { it.id == t.id && it.source == t.source }

    /** Replace only synced library collections after the server accepts a revision. */
    fun replaceSyncedData(likes: List<Track>, playlists: List<CustomPlaylist>) {
        _liked.value = likes.distinctBy { it.id to it.source }
        _playlists.value = playlists.distinctBy { it.id }
        saveLiked()
        savePlaylists()
    }

    /** Ports `toggleLike`: remove on (id, source) match, else prepend (newest-first). */
    fun toggleLike(t: Track) {
        val exists = isLiked(t)
        _liked.value = if (exists) {
            _liked.value.filterNot { it.id == t.id && it.source == t.source }
        } else {
            listOf(t) + _liked.value
        }
        saveLiked()
        // Auto-download a newly-liked song for offline listening when the user opted in
        // and is on an unmetered (Wi-Fi) connection. downloadTrack is a no-op if the song
        // is already saved or downloading.
        if (!exists && settings.autoDownloadLikedOnWifi && isUnmetered()) {
            runCatching { downloadsProvider.get().downloadTrack(t) }
        }
    }

    /** True when the active network is usable and not metered (i.e. Wi-Fi / unmetered). */
    private fun isUnmetered(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    // ---- Playlists -----------------------------------------------------------------

    /** Ports `createPlaylist`: trims, no-op on empty, appends an empty playlist. */
    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _playlists.value = _playlists.value + CustomPlaylist(
            id = System.currentTimeMillis().toString(),
            name = trimmed,
            tracks = emptyList(),
            createdAt = System.currentTimeMillis(),
        )
        savePlaylists()
    }

    /** Ports `createPlaylistWithTracks`. */
    fun createPlaylistWithTracks(name: String, tracks: List<Track>) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _playlists.value = _playlists.value + CustomPlaylist(
            id = System.currentTimeMillis().toString(),
            name = trimmed,
            tracks = tracks,
            createdAt = System.currentTimeMillis(),
        )
        savePlaylists()
    }

    fun deletePlaylist(playlistId: String) {
        _playlists.value = _playlists.value.filterNot { it.id == playlistId }
        savePlaylists()
    }

    /** True if an online or custom playlist with [playlistId] is saved in library. */
    fun isPlaylistSaved(playlistId: String): Boolean =
        _playlists.value.any { it.id == playlistId }

    /** Save or update an online playlist into the library. */
    fun saveOnlinePlaylist(
        id: String,
        name: String,
        tracks: List<Track>,
        coverUrl: String?,
        description: String = "",
    ) {
        val trimmed = name.trim()
        val custom = CustomPlaylist(
            id = id,
            name = if (trimmed.isEmpty()) "Online Playlist" else trimmed,
            tracks = tracks.take(30),
            createdAt = System.currentTimeMillis(),
            description = description.trim(),
            coverUrl = coverUrl,
            isOnline = true,
        )
        _playlists.value = listOf(custom) + _playlists.value.filterNot { it.id == id }
        savePlaylists()
    }

    /**
     * Toggles whether an online playlist is saved in the user's library.
     * Returns true if newly saved, false if removed.
     */
    fun toggleSaveOnlinePlaylist(
        id: String,
        name: String,
        tracks: List<Track>,
        coverUrl: String?,
        description: String = "",
    ): Boolean {
        val exists = isPlaylistSaved(id)
        if (exists) {
            _playlists.value = _playlists.value.filterNot { it.id == id }
        } else {
            val trimmed = name.trim()
            val custom = CustomPlaylist(
                id = id,
                name = if (trimmed.isEmpty()) "Online Playlist" else trimmed,
                tracks = tracks.take(30),
                createdAt = System.currentTimeMillis(),
                description = description.trim(),
                coverUrl = coverUrl,
                isOnline = true,
            )
            _playlists.value = listOf(custom) + _playlists.value
        }
        savePlaylists()
        return !exists
    }

    /** Ports `addTrackToPlaylist`: dedup on **id only**, no-op if already present. */
    fun addTrackToPlaylist(playlistId: String, track: Track) {
        _playlists.value = _playlists.value.map { p ->
            if (p.id == playlistId) {
                if (p.tracks.any { it.id == track.id }) p
                else p.copy(tracks = p.tracks + track)
            } else {
                p
            }
        }
        savePlaylists()
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        _playlists.value = _playlists.value.map { p ->
            if (p.id == playlistId) p.copy(tracks = p.tracks.filterNot { it.id == trackId })
            else p
        }
        savePlaylists()
    }

    /** Edit a playlist's name and/or description. Blank name is ignored (kept as-is). */
    fun updatePlaylistMeta(playlistId: String, name: String, description: String) {
        val trimmedName = name.trim()
        _playlists.value = _playlists.value.map { p ->
            if (p.id == playlistId) {
                p.copy(name = if (trimmedName.isEmpty()) p.name else trimmedName, description = description.trim())
            } else {
                p
            }
        }
        savePlaylists()
    }

    /** Set (or clear, with null) a playlist's chosen cover artwork. */
    fun setPlaylistCover(playlistId: String, coverUrl: String?) {
        _playlists.value = _playlists.value.map { p ->
            if (p.id == playlistId) p.copy(coverUrl = coverUrl) else p
        }
        savePlaylists()
    }

    /** Move a track within a playlist from [from] to [to] (drag-to-reorder). */
    fun reorderPlaylistTracks(playlistId: String, from: Int, to: Int) {
        _playlists.value = _playlists.value.map { p ->
            if (p.id != playlistId) return@map p
            if (from !in p.tracks.indices || to !in p.tracks.indices || from == to) return@map p
            val newTracks = p.tracks.toMutableList().apply { add(to, removeAt(from)) }
            p.copy(tracks = newTracks)
        }
        savePlaylists()
    }

    // ---- Folders -------------------------------------------------------------------

    /** Create a folder; trims and no-ops on a blank name. */
    fun createFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _folders.value = _folders.value + PlaylistFolder(
            id = System.currentTimeMillis().toString(),
            name = trimmed,
            createdAt = System.currentTimeMillis(),
        )
        saveFolders()
    }

    fun renameFolder(folderId: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _folders.value = _folders.value.map { if (it.id == folderId) it.copy(name = trimmed) else it }
        saveFolders()
    }

    /** Delete a folder and move any playlists it held back to the library root. */
    fun deleteFolder(folderId: String) {
        _folders.value = _folders.value.filterNot { it.id == folderId }
        saveFolders()
        val touched = _playlists.value.any { it.folderId == folderId }
        if (touched) {
            _playlists.value = _playlists.value.map { if (it.folderId == folderId) it.copy(folderId = null) else it }
            savePlaylists()
        }
    }

    /** Assign a playlist to [folderId], or pass null to move it back to the root. */
    fun movePlaylistToFolder(playlistId: String, folderId: String?) {
        _playlists.value = _playlists.value.map { p ->
            if (p.id == playlistId) p.copy(folderId = folderId) else p
        }
        savePlaylists()
    }

    /**
     * Replace liked + playlists wholesale from a restored backup and persist. Used by
     * [BackupRepository.restoreFromJson]; either argument may be null to leave that
     * collection untouched.
     */
    fun restoreCollections(liked: List<Track>?, playlists: List<CustomPlaylist>?) {
        if (liked != null) {
            _liked.value = liked
            saveLiked()
        }
        if (playlists != null) {
            _playlists.value = playlists
            savePlaylists()
        }
    }

    /** Serialized snapshots for backup export (single JSON array strings). */
    fun likedJson(): String = json.encodeToString(ListSerializer(Track.serializer()), _liked.value)
    fun playlistsJson(): String = json.encodeToString(ListSerializer(CustomPlaylist.serializer()), _playlists.value)

    /** Smart Replace: rewrite every reference (liked + playlists) to [oldTrackId]. id-only. */
    fun replaceTrack(oldTrackId: String, newTrack: Track) {
        _liked.value = _liked.value.map { if (it.id == oldTrackId) newTrack else it }
        _playlists.value = _playlists.value.map { p ->
            p.copy(tracks = p.tracks.map { if (it.id == oldTrackId) newTrack else it })
        }
        saveLiked()
        savePlaylists()
    }

    private companion object {
        const val KEY_LIKED = "liked_tracks_v2"
        const val KEY_PLAYLISTS = "custom_playlists_v2"
        const val KEY_FOLDERS = "playlist_folders_v1"
    }
}
