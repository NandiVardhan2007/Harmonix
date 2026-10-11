package com.nandu.harmonix.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sleep timer. Direct port of `SleepTimerNotifier` in `sleep_timer_provider.dart`.
 *
 * Modes:
 *  - **Countdown** ([startTimer]) — pause after N minutes, gently fading the volume out
 *    over the final 20 seconds.
 *  - **End of track** ([startEndOfTrack]) — pause when the current song finishes; driven
 *    by [PlaybackManager.trackCompletions].
 *
 * When a timer finishes, playback pauses, volume is restored, and a completion state is
 * raised with a 60-second auto-dismiss countdown (the Flutter app force-closed the app at
 * zero via `exit(0)`; on native we simply stop playback and clear the state — killing the
 * process is hostile and not allowed by Play policy). [extendTimer] restarts the countdown
 * and resumes playback; [dismissCompletion] clears the completion prompt.
 *
 * Singleton so the timer survives screen/VM recreation, matching the Flutter provider.
 */
@Singleton
class SleepTimerController @Inject constructor(
    private val playbackManager: PlaybackManager,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var completionJob: Job? = null

    init {
        // End-of-track mode: when a track completes naturally, finish the timer.
        scope.launch {
            playbackManager.trackCompletions.collect {
                if (_state.value.isActive && _state.value.isEndOfTrack) {
                    finish()
                }
            }
        }
    }

    /** Start a countdown of [minutes]. Ports `startTimer`. */
    fun startTimer(minutes: Int) {
        cancelTimer()
        val totalSeconds = minutes * 60
        val endAt = System.currentTimeMillis() + totalSeconds * 1000L
        _state.value = SleepTimerState(
            isActive = true,
            totalMinutes = minutes,
            secondsRemaining = totalSeconds,
            isEndOfTrack = false,
            isCompleted = false,
            completionCountdown = 60,
        )
        tickerJob = scope.launch {
            while (isActive) {
                delay(1000)
                val remaining = ((endAt - System.currentTimeMillis()) / 1000).toInt()
                if (remaining <= 0) {
                    finish()
                    break
                }
                _state.value = _state.value.copy(secondsRemaining = remaining)
                // Gentle fade-out over the final 20 seconds — transient, scaled against the
                // user's own volume so it isn't clobbered.
                if (remaining <= 20) {
                    playbackManager.fadeVolume((remaining / 20f).coerceIn(0f, 1f))
                }
            }
        }
    }

    /** Stop when the current song completes. Ports `startEndOfTrackTimer`. */
    fun startEndOfTrack() {
        cancelTimer()
        _state.value = SleepTimerState(isActive = true, isEndOfTrack = true, completionCountdown = 60)
    }

    /** Extend by restarting the countdown; resume playback. Ports `extendTimer`. */
    fun extendTimer(additionalMinutes: Int) {
        completionJob?.cancel()
        completionJob = null
        startTimer(additionalMinutes)
        if (!playbackManager.state.value.isPlaying) playbackManager.play()
    }

    /** Dismiss the completion prompt without extending. Ports `dismissCompletion`. */
    fun dismissCompletion() {
        completionJob?.cancel()
        completionJob = null
        _state.value = _state.value.copy(isCompleted = false)
    }

    /** Cancel any active timer and restore full volume. Ports `cancelTimer`. */
    fun cancelTimer() {
        tickerJob?.cancel()
        tickerJob = null
        completionJob?.cancel()
        completionJob = null
        _state.value = SleepTimerState()
        playbackManager.restoreVolume()
    }

    /**
     * Timer finished: pause playback, restore volume, raise the completion prompt, and
     * begin the 60s auto-dismiss. Ports `_onTimerFinished` (minus the hostile `exit(0)`;
     * at zero we just stop playback cleanly).
     */
    private fun finish() {
        tickerJob?.cancel()
        tickerJob = null
        if (playbackManager.state.value.isPlaying) playbackManager.pause()
        playbackManager.restoreVolume()
        _state.value = _state.value.copy(isActive = false, isCompleted = true, completionCountdown = 60)

        completionJob = scope.launch {
            while (isActive) {
                delay(1000)
                val next = _state.value.completionCountdown - 1
                if (next <= 0) {
                    // Auto-close equivalent: stop playback and clear (no process kill).
                    playbackManager.stop()
                    _state.value = SleepTimerState()
                    break
                }
                _state.value = _state.value.copy(completionCountdown = next)
            }
        }
    }
}

/** UI state for the sleep timer. Ports `SleepTimerState`. */
data class SleepTimerState(
    val isActive: Boolean = false,
    val totalMinutes: Int = 0,
    val secondsRemaining: Int = 0,
    val isEndOfTrack: Boolean = false,
    val isCompleted: Boolean = false,
    val completionCountdown: Int = 60,
) {
    /** "End of song" or "MM:SS". Ports `formattedRemaining`. */
    val formattedRemaining: String
        get() {
            if (isEndOfTrack) return "End of song"
            val m = secondsRemaining / 60
            val s = secondsRemaining % 60
            return "${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
        }
}
