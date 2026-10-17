package com.nandu.harmonix.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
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

    val colorScheme = if (darkTheme) darkScheme(animatedAccent, animatedBright) else lightScheme(animatedAccent, animatedDeep)
    val typography = remember(fontStyle) { getHarmonixTypography(fontStyle) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalHarmonixColors provides dynamicColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
