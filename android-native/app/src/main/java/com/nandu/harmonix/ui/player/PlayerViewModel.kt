package com.nandu.harmonix.ui.player

import androidx.lifecycle.ViewModel
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.playback.PlaybackManager
import com.nandu.harmonix.playback.PlayerUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Thin Compose-facing wrapper over the singleton [PlaybackManager]. Holds no state of
 * its own — it re-exposes the manager's flows and forwards transport commands, so any
 * screen that injects it observes the exact same playback state (the manager outlives
 * every ViewModel). Replaces the read/command surface of the Flutter `playerProvider`.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val manager: PlaybackManager,
) : ViewModel() {

    val state: StateFlow<PlayerUiState> = manager.state
    val positionMs: StateFlow<Long> = manager.positionMs
    val durationMs: StateFlow<Long> = manager.durationMs

    fun playTrack(track: Track) = manager.playTrack(track)
    fun startRadio(seed: Track) = manager.startRadio(seed)
    fun playQueue(tracks: List<Track>, startIndex: Int = 0) = manager.playQueue(tracks, startIndex)
    fun addToQueue(track: Track) = manager.addToQueue(track)
    fun playNext(track: Track) = manager.playNext(track)
    fun removeFromQueue(index: Int) = manager.removeFromQueue(index)
    fun reorderQueue(from: Int, to: Int) = manager.reorderQueue(from, to)
    fun jumpToQueueIndex(index: Int) = manager.jumpToQueueIndex(index)

    fun togglePlay() = manager.togglePlay()
    fun next() = manager.next()
    fun previous() = manager.previous()
    fun seekTo(positionMs: Long) = manager.seekTo(positionMs)
    fun setSpeed(speed: Float) = manager.setSpeed(speed)
    fun setVolume(volume: Float) = manager.setVolume(volume)
    fun toggleShuffle() = manager.toggleShuffle()
    fun cycleRepeat() = manager.cycleRepeat()
    fun setAutoplayEnabled(enabled: Boolean) = manager.setAutoplayEnabled(enabled)
    fun setCrossfadeSeconds(seconds: Int) = manager.setCrossfadeSeconds(seconds)
    fun stop() = manager.stop()
}
