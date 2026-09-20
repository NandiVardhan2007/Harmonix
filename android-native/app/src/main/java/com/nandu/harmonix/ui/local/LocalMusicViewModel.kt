package com.nandu.harmonix.ui.local

import androidx.lifecycle.ViewModel
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.LocalMusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Compose-facing wrapper over the singleton [LocalMusicRepository]. Exposes the scanned
 * on-device track list + scan state, plus the scan/remove/clear actions used by the
 * Settings "Local Music" section and any local-songs list.
 */
@HiltViewModel
class LocalMusicViewModel @Inject constructor(
    private val repository: LocalMusicRepository,
) : ViewModel() {

    val tracks: StateFlow<List<Track>> = repository.tracks
    val isScanning: StateFlow<Boolean> = repository.isScanning

    fun scan() = repository.scan()
    fun removeTrack(trackId: String) = repository.removeTrack(trackId)
    fun clearAll() = repository.clearAll()
}
