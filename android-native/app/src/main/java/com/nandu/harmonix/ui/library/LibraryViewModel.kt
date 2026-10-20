package com.nandu.harmonix.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.data.model.PlaylistFolder
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.HistoryRepository
import com.nandu.harmonix.data.source.LibraryRepository
import com.nandu.harmonix.data.sync.SyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Compose-facing wrapper over the singleton [LibraryRepository] + [HistoryRepository].
 * Holds no state of its own — re-exposes their flows and forwards mutations, so every
 * screen and every [com.nandu.harmonix.ui.components.TrackTile] observes the same liked/
 * playlist truth (the repos outlive each ViewModel). Replaces the read/command surface
 * of the Flutter `libraryProvider` + `historyProvider`.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val history: HistoryRepository,
    private val sync: SyncRepository,
) : ViewModel() {

    val liked: StateFlow<List<Track>> = library.liked
    val playlists: StateFlow<List<CustomPlaylist>> = library.playlists
    val folders: StateFlow<List<PlaylistFolder>> = library.folders
    val recentlyPlayed: StateFlow<List<Track>> = history.history

    fun isLiked(t: Track): Boolean = library.isLiked(t)
    fun toggleLike(t: Track) {
        library.toggleLike(t)
        triggerCloudSync()
    }

    fun clearHistory() = history.clear()

    fun isPlaylistSaved(playlistId: String): Boolean = library.isPlaylistSaved(playlistId)
    fun toggleSaveOnlinePlaylist(
        id: String,
        name: String,
        tracks: List<Track>,
        coverUrl: String?,
        description: String = "",
    ): Boolean {
        val result = library.toggleSaveOnlinePlaylist(id, name, tracks, coverUrl, description)
        triggerCloudSync()
        return result
    }

    fun createPlaylist(name: String) {
        library.createPlaylist(name)
        triggerCloudSync()
    }

    fun createPlaylistWithTracks(name: String, tracks: List<Track>) {
        library.createPlaylistWithTracks(name, tracks)
        triggerCloudSync()
    }

    fun deletePlaylist(id: String) {
        library.deletePlaylist(id)
        triggerCloudSync()
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        library.addTrackToPlaylist(playlistId, track)
        triggerCloudSync()
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        library.removeTrackFromPlaylist(playlistId, trackId)
        triggerCloudSync()
    }

    fun updatePlaylistMeta(playlistId: String, name: String, description: String) {
        library.updatePlaylistMeta(playlistId, name, description)
        triggerCloudSync()
    }

    fun setPlaylistCover(playlistId: String, coverUrl: String?) {
        library.setPlaylistCover(playlistId, coverUrl)
        triggerCloudSync()
    }

    fun reorderPlaylistTracks(playlistId: String, from: Int, to: Int) {
        library.reorderPlaylistTracks(playlistId, from, to)
        triggerCloudSync()
    }

    fun createFolder(name: String) = library.createFolder(name)
    fun renameFolder(folderId: String, name: String) = library.renameFolder(folderId, name)
    fun deleteFolder(folderId: String) = library.deleteFolder(folderId)
    fun movePlaylistToFolder(playlistId: String, folderId: String?) =
        library.movePlaylistToFolder(playlistId, folderId)

    fun syncNow() {
        triggerCloudSync()
    }

    private fun triggerCloudSync() {
        viewModelScope.launch {
            runCatching { sync.sync() }
        }
    }
}
