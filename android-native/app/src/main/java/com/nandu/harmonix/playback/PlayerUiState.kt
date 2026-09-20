package com.nandu.harmonix.playback

import com.nandu.harmonix.data.model.Track

/** Repeat mode, ported from Flutter `RepeatModeType`. */
enum class RepeatMode { OFF, ALL, ONE }

/**
 * Observable playback state. Ported from `PlayerState` in
 * `lib/providers/player_provider.dart`. [queue]/[originalQueue] keep the shuffle
 * source-of-truth, [index] is the position in [queue].
 */
data class PlayerUiState(
    val current: Track? = null,
    val queue: List<Track> = emptyList(),
    val originalQueue: List<Track> = emptyList(),
    val index: Int = -1,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val isBuffering: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val speed: Float = 1.0f,
    val volume: Float = 1.0f,
    val isAutoplayEnabled: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val errorMessage: String? = null,
) {
    val hasNext: Boolean get() = index in 0 until (queue.size - 1) || repeat == RepeatMode.ALL
    val hasPrev: Boolean get() = index > 0 || repeat == RepeatMode.ALL
}
