package com.nandu.harmonix.ui.sleep

import androidx.lifecycle.ViewModel
import com.nandu.harmonix.playback.SleepTimerController
import com.nandu.harmonix.playback.SleepTimerState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Thin Compose-facing wrapper over the singleton [SleepTimerController], mirroring
 * [com.nandu.harmonix.ui.player.PlayerViewModel]'s pattern. Any screen/dialog that injects
 * it observes the same timer state.
 */
@HiltViewModel
class SleepTimerViewModel @Inject constructor(
    private val controller: SleepTimerController,
) : ViewModel() {

    val state: StateFlow<SleepTimerState> = controller.state

    fun start(minutes: Int) = controller.startTimer(minutes)
    fun startEndOfTrack() = controller.startEndOfTrack()
    fun cancel() = controller.cancelTimer()
    fun extend(minutes: Int) = controller.extendTimer(minutes)
    fun dismissCompletion() = controller.dismissCompletion()

    /** Completion-dialog "Stop now": clear the timer without waiting for auto-close. */
    fun stopNow() = controller.cancelTimer()
}
