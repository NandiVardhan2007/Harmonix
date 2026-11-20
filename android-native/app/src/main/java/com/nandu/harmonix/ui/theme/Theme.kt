package com.nandu.harmonix.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private const val THEME_TRANSITION_MS = 600

/**
 * Interpolates every ColorScheme token over a 600ms tween for smooth
 * track-to-track and theme-to-theme transitions.
 */
@Composable
fun animateColorScheme(target: ColorScheme): ColorScheme {
    @Composable
    fun a(color: Color) = animateColorAsState(color, tween(THEME_TRANSITION_MS), label = "themeColor").value
    return target.copy(
        primary = a(target.primary),
        onPrimary = a(target.onPrimary),
        primaryContainer = a(target.primaryContainer),
        onPrimaryContainer = a(target.onPrimaryContainer),
        inversePrimary = a(target.inversePrimary),
        secondary = a(target.secondary),
        onSecondary = a(target.onSecondary),
        secondaryContainer = a(target.secondaryContainer),
        onSecondaryContainer = a(target.onSecondaryContainer),
        tertiary = a(target.tertiary),
        onTertiary = a(target.onTertiary),
        tertiaryContainer = a(target.tertiaryContainer),
        onTertiaryContainer = a(target.onTertiaryContainer),
        background = a(target.background),
        onBackground = a(target.onBackground),
        surface = a(target.surface),
        onSurface = a(target.onSurface),
        surfaceVariant = a(target.surfaceVariant),
        onSurfaceVariant = a(target.onSurfaceVariant),
        surfaceTint = a(target.surfaceTint),
        surfaceContainerLowest = a(target.surfaceContainerLowest),
        surfaceContainerLow = a(target.surfaceContainerLow),
        surfaceContainer = a(target.surfaceContainer),
        surfaceContainerHigh = a(target.surfaceContainerHigh),
        surfaceContainerHighest = a(target.surfaceContainerHighest),
        outline = a(target.outline),
        outlineVariant = a(target.outlineVariant),
    )
}


private fun darkScheme(accent: Color, accentBright: Color) = darkColorScheme(
    primary = accent,
    onPrimary = onAccentFor(accent),
    secondary = accent,
    onSecondary = onAccentFor(accent),
    tertiary = HarmonixColors.Cyan,
    background = HarmonixColors.Background,
    onBackground = HarmonixColors.White,
    surface = HarmonixColors.Surface,
    onSurface = HarmonixColors.White,
    surfaceVariant = HarmonixColors.SurfaceHi,
    onSurfaceVariant = HarmonixColors.White70,
    surfaceContainerHighest = HarmonixColors.SurfaceElevated,
    outline = HarmonixColors.Faint,
    outlineVariant = HarmonixColors.Border.copy(alpha = 0.1f),
    error = accentBright,
    onError = HarmonixColors.White,
)

private fun lightScheme(accent: Color, accentDeep: Color) = lightColorScheme(
    primary = accent,
    onPrimary = onAccentFor(accent),
    secondary = accent,
    onSecondary = onAccentFor(accent),
    tertiary = HarmonixColors.Cyan,
    background = HarmonixColors.LightBackground,
    onBackground = HarmonixColors.LightTextPrimary,
    surface = HarmonixColors.LightSurface,
    onSurface = HarmonixColors.LightTextPrimary,
    surfaceVariant = HarmonixColors.LightSurfaceAlt,
    onSurfaceVariant = HarmonixColors.LightTextSecondary,
    surfaceContainerHighest = HarmonixColors.LightSurfaceAlt,
    outline = HarmonixColors.LightTextFaint,
    outlineVariant = HarmonixColors.LightTextFaint.copy(alpha = 0.3f),
    error = accentDeep,
    onError = HarmonixColors.White,
)

/**
 * Root theme. Dark by default; [accentIndex] mirrors the user's selected accent.
 * Color switching uses [animateColorAsState] for a fluid 400ms transition across all
 * UI components connected to [HarmonixColors.Accent].
 */
@Composable
fun HarmonixTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentIndex: Int = 0,
    fontStyle: String = "default",
    content: @Composable () -> Unit,
) {
    val targetAccent = accentFor(accentIndex)
    val targetBright = accentBrightFor(accentIndex)
    val targetDeep = accentDeepFor(accentIndex)
    val targetWarm = accentWarmFor(accentIndex)

    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 400),
        label = "HarmonixAccentAnimation",
    )
    val animatedBright by animateColorAsState(
        targetValue = targetBright,
        animationSpec = tween(durationMillis = 400),
        label = "HarmonixBrightAnimation",
    )
    val animatedDeep by animateColorAsState(
        targetValue = targetDeep,
        animationSpec = tween(durationMillis = 400),
        label = "HarmonixDeepAnimation",
    )
    val animatedWarm by animateColorAsState(
        targetValue = targetWarm,
        animationSpec = tween(durationMillis = 400),
        label = "HarmonixWarmAnimation",
    )

    val dynamicColors = remember(animatedAccent, animatedBright, animatedDeep, animatedWarm) {
        HarmonixDynamicColors(
            accent = animatedAccent,
            accentBright = animatedBright,
            accentDeep = animatedDeep,
            accentWarm = animatedWarm,
        )
    }

    val rawScheme = if (darkTheme) {
        darkScheme(targetAccent, targetBright)
    } else {
        lightScheme(targetAccent, targetDeep)
    }
    val animatedM3Scheme = animateColorScheme(rawScheme)
    val typography = remember(fontStyle) { getHarmonixTypography(fontStyle) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            runCatching {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.setDecorFitsSystemWindows(window, false)
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalHarmonixColors provides dynamicColors,
    ) {
        MaterialTheme(
            colorScheme = animatedM3Scheme,
            typography = typography,
            content = content,
        )
    }
}
