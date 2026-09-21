package com.nandu.harmonix.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

/**
 * Wraps [content] so it scales down while pressed and springs back on release, with an
 * optional light haptic on tap. Ports the Flutter `PressableScale` used across every
 * tappable card/row/button in the app.
 *
 * [pressedScale] defaults to 0.96 (the Flutter default); callers pass tighter values
 * (0.9–0.82) for buttons. Both press-down and release run on a physics [spring] so the
 * element settles with a natural, lightly-overshooting bounce instead of a linear tween —
 * the tactile feel premium apps use. Set [haptic] false to suppress the tap haptic (some
 * callers fire their own).
 */
@Composable
fun PressableScale(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    pressedScale: Float = 0.96f,
    haptic: Boolean = true,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val reducedMotion = LocalReducedMotion.current
    val scale by animateFloatAsState(
        // Reduced motion: hold at full scale so there's no springy movement.
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        // Physics spring: low damping gives a subtle bounce-back on release; medium-high
        // stiffness keeps press-down snappy so feedback still lands within ~100ms.
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressableScale",
    )
    val hapticFeedback = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = {
                        if (haptic) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTap()
                    },
                )
            },
    ) {
        content()
    }
}
