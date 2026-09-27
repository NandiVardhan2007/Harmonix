package com.nandu.harmonix.ui.downloads

import androidx.lifecycle.ViewModel
import com.nandu.harmonix.data.model.DownloadedTrack
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.DownloadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Compose-facing wrapper over the singleton [DownloadRepository]. Exposes the download
 * map, per-track progress, and active set, plus the download/delete actions used by the
 * options sheet and the Downloads screen.
 */
@HiltViewModel
class DownloadViewModel @Inject constructor(
    private val repository: DownloadRepository,
) : ViewModel() {

    val downloads: StateFlow<Map<String, DownloadedTrack>> = repository.downloads
    val progress: StateFlow<Map<String, Float>> = repository.progress
    val activeIds: StateFlow<Set<String>> = repository.activeIds

    fun isDownloaded(trackId: String): Boolean = repository.isDownloaded(trackId)
    fun isDownloading(trackId: String): Boolean = repository.isDownloading(trackId)

    /** Total bytes across all completed downloads (for the Settings storage stat). */
    val totalSizeBytes: Long get() = repository.totalSizeBytes

    fun download(track: Track) = repository.downloadTrack(track)
    fun downloadPlaylist(tracks: List<Track>) = repository.downloadPlaylist(tracks)
    fun cancel(trackId: String) = repository.cancelDownload(trackId)
    fun delete(trackId: String) = repository.deleteDownload(trackId)
    fun clearAll() = repository.clearAllDownloads()
}
