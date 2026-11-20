package com.nandu.harmonix.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Shared toggle for Liquid Glass materials. Enabled by default. */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { true }

@Composable
fun isDeviceGlassCapable(): Boolean {
    val view = LocalView.current
    if (view.isInEditMode) return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    if (!view.isHardwareAccelerated) return false
    val context = LocalContext.current
    val am = remember(context) {
        runCatching { context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
    }
    if (am?.isLowRamDevice == true) return false
    return true
}

@Composable
fun isLiquidGlassSupported(): Boolean =
    LocalLiquidGlassEnabled.current && isDeviceGlassCapable()

/**
 * Press/hold state holder for a single liquid-glass surface.
 * Responsive spring press 0 -> 1, observe-only drag so click actions persist.
 */
class GlassInteraction(
    private val animationScope: CoroutineScope,
) {
    private val pressSpec = spring(dampingRatio = 0.5f, stiffness = 300f, visibilityThreshold = 0.001f)
    private val pressAnimation = Animatable(0f, 0.001f)

    /** 0f at rest, animating to 1f while pressed. */
    val pressProgress: Float get() = pressAnimation.value

    /** Local-space touch point used as the center of the specular glow. */
    var touchPosition by mutableStateOf(Offset.Zero)
        private set

    suspend fun detectPress(pointer: PointerInputScope) =
        with(pointer) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                touchPosition = down.position
                animationScope.launch { pressAnimation.animateTo(1f, pressSpec) }

                var pointerId = down.id
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.fastFirstOrNull { it.id == pointerId } ?: break
                    if (change.changedToUpIgnoreConsumed()) {
                        animationScope.launch { pressAnimation.animateTo(0f, pressSpec) }
                        break
                    }
                    if (change.positionChange() != Offset.Zero) {
                        touchPosition = change.position
                    }
                }
            }
        }
}

@Composable
fun rememberGlassInteraction(): GlassInteraction {
    val scope = rememberCoroutineScope()
    return remember(scope) { GlassInteraction(scope) }
}

object GlassRecipe {
    const val MIN_SCRIM = 0.18f
    const val MAX_SCRIM = 0.56f
    const val DEFAULT_PRESSED_SCALE = 1.04f
}

/**
 * Interactive liquid-glass surface modifier with specular glow and elastic deformation.
 */
@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape = SquircleMedium,
    isDark: Boolean = true,
    interactive: Boolean = true,
    pressedScale: Float = GlassRecipe.DEFAULT_PRESSED_SCALE,
): Modifier {
    if (!isLiquidGlassSupported()) {
        return this
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f))
    }

    val interaction = if (interactive) rememberGlassInteraction() else null

    return this
        .clip(shape)
        .graphicsLayer {
            if (interaction != null) {
                val scale = lerp(1f, pressedScale, interaction.pressProgress)
                scaleX = scale
                scaleY = scale
            }
        }
        .drawBehind {
            // Base scrim layer
            val scrimColor = if (isDark) Color(0xFF141416) else Color(0xFFF0F0F4)
            drawRect(scrimColor.copy(alpha = 0.72f))

            // Specular sheen light reflection
            val press = interaction?.pressProgress ?: 0f
            if (press > 0f) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f * press),
                            Color.Transparent,
                        ),
                        center = interaction?.touchPosition ?: Offset(size.width / 2f, size.height / 2f),
                        radius = size.minDimension * 1.2f,
                    ),
                    blendMode = BlendMode.Plus,
                )
            }

            // Top specular rim sheen
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (isDark) 0.12f else 0.25f),
                    0.4f to Color.Transparent,
                ),
            )
        }
        .then(
            if (interaction != null) {
                Modifier.pointerInput(interaction) { interaction.detectPress(this) }
            } else {
                Modifier
            },
        )
}

/**
 * Floating action pill hosting controls in a Liquid Glass shell.
 */
@Composable
fun LiquidGlassActionPill(
    modifier: Modifier = Modifier,
    shape: Shape = SquirclePill,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.liquidGlassSurface(shape = shape),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
