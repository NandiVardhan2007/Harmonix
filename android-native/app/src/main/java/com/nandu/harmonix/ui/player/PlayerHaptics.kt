package com.nandu.harmonix.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Scrub detents: a tick as the thumb is picked up, one per 2% travelled, a thud on release. */
internal class ScrubHaptics(private val haptics: HapticFeedback) {
    private var step = -1

    fun onScrub(fraction: Float) {
        val now = (fraction * 50).toInt()
        if (step == -1) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        else if (now != step) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        step = now
    }

    fun onRelease() {
        if (step != -1) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        step = -1
    }
}

@Composable
internal fun rememberScrubHaptics(): ScrubHaptics {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { ScrubHaptics(haptics) }
}

/** Action behind a haptic tick, so a player control is felt as it is pressed. */
@Composable
internal fun hapticClick(
    type: HapticFeedbackType = HapticFeedbackType.LongPress,
    action: () -> Unit,
): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return {
        haptics.performHapticFeedback(type)
        action()
    }
}
