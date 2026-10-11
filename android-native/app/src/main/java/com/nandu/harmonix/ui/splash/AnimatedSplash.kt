package com.nandu.harmonix.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.R
import com.nandu.harmonix.ui.components.LocalReducedMotion
import kotlinx.coroutines.launch

/**
 * Google-style animated intro, shown once on launch over the pure-black canvas:
 *
 *  1. **Logo in** — the Harmonix mark fades in and settles from a slight scale-up.
 *  2. **Wordmark out** — "Harmonix" reveals to the right of the mark; the pair stays
 *     optically centred because the group slides left by half the (measured) wordmark
 *     advance as the text appears.
 *  3. **Collapse** — the wordmark retracts back into the mark.
 *  4. **Hand-off** — the mark gives a small confident pop and the whole scene fades,
 *     then [onFinished] swaps in the app.
 *
 * Layered after the system (cold-start) splash so the transition reads as one motion:
 * static mark on black → this choreography → app.
 */
@Composable
fun AnimatedSplash(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val finish by rememberUpdatedState(onFinished)
    val reducedMotion = LocalReducedMotion.current

    // Animated drivers.
    val logoScale = remember { Animatable(0.7f) }
    val logoAlpha = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }      // 0 = collapsed into logo, 1 = wordmark out
    val sceneAlpha = remember { Animatable(1f) }
    val popScale = remember { Animatable(1f) }     // final confident pop

    // Measured wordmark advance (text width + gap), used to keep the pair centred.
    var advancePx by remember { mutableIntStateOf(0) }
    val gapPx = with(density) { 14.dp.toPx() }

    val easeOut = remember { CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f) }
    val easeInOut = remember { CubicBezierEasing(0.65f, 0.05f, 0.36f, 1f) }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            // Honour "remove animations": show the fully-revealed mark briefly, no motion.
            logoAlpha.snapTo(1f)
            logoScale.snapTo(1f)
            reveal.snapTo(1f)
            kotlinx.coroutines.delay(650)
            finish()
            return@LaunchedEffect
        }
        // 1. Logo in — fade and spring-settle the scale together so it feels alive, not stiff.
        launch { logoAlpha.animateTo(1f, tween(340, easing = easeOut)) }
        logoScale.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        )
        // 2. Wordmark expands out.
        reveal.animateTo(1f, tween(560, easing = easeOut))
        // 3. Hold, then collapse back into the mark.
        kotlinx.coroutines.delay(600)
        reveal.animateTo(0f, tween(460, easing = easeInOut))
        // 4. Small confident pop, then crossfade to the app underneath.
        launch { popScale.animateTo(1.1f, tween(220, easing = easeOut)) }
        sceneAlpha.animateTo(0f, tween(300, easing = easeOut))
        finish()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .alpha(sceneAlpha.value),
        contentAlignment = Alignment.Center,
    ) {
        // The Row always lays out at full width (logo + gap + wordmark), so it is optically
        // centred only when fully revealed. While collapsed, the invisible wordmark still
        // occupies space and pushes the logo left — so we shift the group RIGHT by half the
        // wordmark advance, fading that correction out to zero as it reveals. This keeps the
        // mark dead-centre when collapsed and the pair dead-centre when out (no side drift).
        val groupShiftPx = (advancePx + gapPx) / 2f * (1f - reveal.value)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                translationX = groupShiftPx
                scaleX = popScale.value
                scaleY = popScale.value
            },
        ) {
            Image(
                painter = painterResource(R.drawable.ic_harmonix_symbol),
                contentDescription = "Harmonix",
                modifier = Modifier
                    .size(64.dp)
                    .graphicsLayer {
                        alpha = logoAlpha.value
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    },
            )

            Spacer(Modifier.width(14.dp))

            // Wordmark: fades + emerges from behind the mark as it reveals.
            Box(
                modifier = Modifier
                    .onSizeChanged { advancePx = it.width }
                    .graphicsLayer {
                        alpha = reveal.value
                        translationX = -(1f - reveal.value) * with(density) { 24.dp.toPx() }
                    },
            ) {
                androidx.compose.material3.Text(
                    text = "Harmonix",
                    color = Color.White,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1).sp,
                )
            }
        }
    }
}
