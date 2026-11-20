package com.nandu.harmonix.ui.player

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Android Graphics Shading Language (AGSL) program for GPU-driven fluid artwork distortion.
 * Features dual-axis non-linear quadratic twist coordinates and multi-orbit texture sampling.
 */
private const val FLUID_SHADER_SRC = """
    uniform shader curArt;
    uniform shader prevArt;
    uniform float2 curArtSize;
    uniform float2 prevArtSize;
    uniform float fade;
    uniform float2 twistA;
    uniform float2 twistB;
    uniform float twistRadius;
    uniform float twistAngle;
    uniform float saturation;
    uniform float brightness;
    uniform float contrast;

    float2 twist(float2 coord, float2 offset, float radius, float angle) {
        float2 d = coord - offset;
        float dist = length(d);
        if (dist < radius) {
            float ratio = (radius - dist) / radius;
            float a = ratio * ratio * angle;
            float s = sin(a);
            float c = cos(a);
            d = float2(d.x * c - d.y * s, d.x * s + d.y * c);
        }
        return d + offset;
    }

    half4 main(float2 fragCoord) {
        float2 p = twist(fragCoord, twistA, twistRadius, twistAngle);
        p = twist(p, twistB, twistRadius, -twistAngle);

        float2 uv = clamp(p / curArtSize, 0.0, 1.0);
        float3 cur = float3(curArt.eval(uv * curArtSize).rgb);
        float3 prv = float3(prevArt.eval(uv * prevArtSize).rgb);
        float3 c = mix(prv, cur, fade);

        float mid = (c.r + c.g + c.b) / 3.0;
        c = float3(mid) + (c - float3(mid)) * saturation;
        c *= brightness;
        c = c * (1.0 + contrast) - float3(0.5 * contrast);
        return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
    }
"""

@Composable
fun FluidArtworkBackground(
    currentBitmap: Bitmap?,
    previousBitmap: Bitmap? = currentBitmap,
    modifier: Modifier = Modifier,
    fadeProgress: Float = 1.0f,
    energyPulse: Float = 0f,
) {
    if (currentBitmap == null) {
        Box(modifier = modifier.fillMaxSize())
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslFluidBackground(
            currentBitmap = currentBitmap,
            previousBitmap = previousBitmap ?: currentBitmap,
            fadeProgress = fadeProgress,
            energyPulse = energyPulse,
            modifier = modifier,
        )
    } else {
        // Fallback for pre-API 33 devices
        LegacyFluidBackground(
            bitmap = currentBitmap,
            modifier = modifier,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslFluidBackground(
    currentBitmap: Bitmap,
    previousBitmap: Bitmap,
    fadeProgress: Float,
    energyPulse: Float,
    modifier: Modifier = Modifier,
) {
    val shader = remember { RuntimeShader(FLUID_SHADER_SRC) }
    val paint = remember { Paint() }

    val infiniteTransition = rememberInfiniteTransition(label = "fluidMotion")
    val timeAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "timeAngle",
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    renderEffect = RenderEffect.createBlurEffect(
                        48f,
                        48f,
                        Shader.TileMode.CLAMP,
                    ).asComposeRenderEffect()
                }
            },
    ) {
        val w = size.width
        val h = size.height

        val curShader = BitmapShader(currentBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val prevShader = BitmapShader(previousBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)

        shader.setInputShader("curArt", curShader)
        shader.setInputShader("prevArt", prevShader)
        shader.setFloatUniform("curArtSize", currentBitmap.width.toFloat(), currentBitmap.height.toFloat())
        shader.setFloatUniform("prevArtSize", previousBitmap.width.toFloat(), previousBitmap.height.toFloat())
        shader.setFloatUniform("fade", fadeProgress.coerceIn(0f, 1f))

        // Dynamic twist centers with orbital motion
        val twistAx = w * (0.35f + 0.15f * cos(timeAngle))
        val twistAy = h * (0.45f + 0.15f * sin(timeAngle))
        val twistBx = w * (0.65f - 0.15f * cos(timeAngle))
        val twistBy = h * (0.55f - 0.15f * sin(timeAngle))

        shader.setFloatUniform("twistA", twistAx, twistAy)
        shader.setFloatUniform("twistB", twistBx, twistBy)
        
        // Base twist radius + live bass energy pulse
        val baseRadius = maxOf(w, h) * 0.6f
        shader.setFloatUniform("twistRadius", baseRadius * (1f + 0.18f * energyPulse))
        shader.setFloatUniform("twistAngle", 0.75f + 0.25f * sin(timeAngle))

        shader.setFloatUniform("saturation", 1.25f)
        shader.setFloatUniform("brightness", 0.92f)
        shader.setFloatUniform("contrast", 0.12f)

        paint.shader = shader
        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
    }
}

@Composable
private fun LegacyFluidBackground(
    bitmap: Bitmap,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .blur(32.dp),
    ) {
        val paint = Paint().apply {
            shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}
