package com.nandu.harmonix.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * A left-to-right light sweep over a placeholder surface — the premium "loading" shimmer.
 * Apply to any skeleton box (already clipped to its shape) instead of a flat static tint.
 * Respects reduced-motion via [LocalReducedMotion]: falls back to a plain surface fill so
 * the shimmer never animates when the user has asked the system to minimise motion.
 */
fun Modifier.shimmer(): Modifier = composed {
    val reduced = LocalReducedMotion.current
    if (reduced) {
        return@composed this.background(HarmonixColors.SurfaceHi.copy(alpha = 0.6f))
    }
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerX",
    )
    val base = HarmonixColors.SurfaceHi.copy(alpha = 0.55f)
    val highlight = HarmonixColors.SurfaceHi.copy(alpha = 0.95f)
    this.background(
        Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(x * 300f, 0f),
            end = Offset(x * 300f + 300f, 300f),
        ),
    )
}
