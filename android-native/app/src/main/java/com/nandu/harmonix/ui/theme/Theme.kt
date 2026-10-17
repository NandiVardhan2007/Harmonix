package com.nandu.harmonix.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Readable foreground for a given accent. A light accent (e.g. the Pearl option,
 * `accentFor(5)` = #F1F1F1) needs near-black text/icons; a fixed white `onPrimary`
 * made those controls invisible (white-on-near-white). Chosen by accent luminance.
 */
private fun onAccentFor(accent: Color): Color =
    if (accent.luminance() > 0.5f) Color(0xFF0A0A0A) else HarmonixColors.White

private fun darkScheme(accent: Color) = darkColorScheme(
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
    error = HarmonixColors.AccentBright,
    onError = HarmonixColors.White,
)

private fun lightScheme(accent: Color) = lightColorScheme(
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
    error = HarmonixColors.AccentDeep,
    onError = HarmonixColors.White,
)

/**
 * Root theme. Dark by default (the shipped app is pure-black YouTube Music);
 * [darkTheme] follows the system unless overridden. [accentIndex] mirrors
 * `AppTheme.accentFor` (0 = YouTube red).
 */
@Composable
fun HarmonixTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentIndex: Int = 0,
    fontStyle: String = "default",
    content: @Composable () -> Unit,
) {
    val accent = accentFor(accentIndex)
    val colorScheme = if (darkTheme) darkScheme(accent) else lightScheme(accent)
    val typography = androidx.compose.runtime.remember(fontStyle) { getHarmonixTypography(fontStyle) }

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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content,
    )
}
