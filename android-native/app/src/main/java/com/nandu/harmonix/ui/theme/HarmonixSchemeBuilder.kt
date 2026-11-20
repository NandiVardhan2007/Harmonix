package com.nandu.harmonix.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeNeutral
import com.google.android.material.color.utilities.TonalPalette
import com.google.android.material.color.utilities.Variant
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Builds Material Design 3 color schemes using the SchemeNeutral (reduced-chroma)
 * dynamic theming architecture, tuned to deeply muted, dark obsidian tones while
 * preserving 100% cover art direction and contrast accessibility.
 */
object HarmonixSchemeBuilder {

    private val mdc = MaterialDynamicColors()

    private fun parseColor(hex: String, fallback: Int = 0xFF1ED760.toInt()): Int {
        val clean = hex.trim()
        val formatted = if (clean.startsWith("#")) clean else "#$clean"
        return runCatching { android.graphics.Color.parseColor(formatted) }.getOrDefault(fallback)
    }

    /** Extracts just the hue (0-360) from a hex color. */
    fun hueOf(hex: String): Int {
        val clean = hex.removePrefix("#")
        if (clean.length < 6) return 0
        val rgb = clean.take(6).toIntOrNull(16) ?: return 0
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        if (max == min) return 0
        val d = max - min
        val h = when (max) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } / 6f
        return (h * 360f).roundToInt().let { ((it % 360) + 360) % 360 }
    }

    /** HSL saturation (0-1) of a hex colour; 0 for anything unparseable. */
    fun saturationOf(hex: String): Float {
        val rgb = hex.removePrefix("#").take(6).toIntOrNull(16) ?: return 0f
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val span = 1f - abs(max + min - 1f)
        return if (span <= 0f) 0f else (max - min) / span
    }

    /** True for grey/black/white seeds: their hue is meaningless. */
    fun isAchromatic(hex: String): Boolean = saturationOf(hex) < 0.1f

    private fun DynamicScheme.toComposeColorScheme(): ColorScheme {
        return if (this.isDark) {
            ColorScheme(
                primary = Color(mdc.primary().getArgb(this)),
                onPrimary = Color(mdc.onPrimary().getArgb(this)),
                primaryContainer = Color(mdc.primaryContainer().getArgb(this)),
                onPrimaryContainer = Color(mdc.onPrimaryContainer().getArgb(this)),
                inversePrimary = Color(mdc.inversePrimary().getArgb(this)),
                secondary = Color(mdc.secondary().getArgb(this)),
                onSecondary = Color(mdc.onSecondary().getArgb(this)),
                secondaryContainer = Color(mdc.secondaryContainer().getArgb(this)),
                onSecondaryContainer = Color(mdc.onSecondaryContainer().getArgb(this)),
                tertiary = Color(mdc.tertiary().getArgb(this)),
                onTertiary = Color(mdc.onTertiary().getArgb(this)),
                tertiaryContainer = Color(mdc.tertiaryContainer().getArgb(this)),
                onTertiaryContainer = Color(mdc.onTertiaryContainer().getArgb(this)),
                background = HarmonixColors.ObsidianBackground,
                onBackground = Color(mdc.onBackground().getArgb(this)),
                surface = HarmonixColors.ObsidianSurface,
                onSurface = Color(mdc.onSurface().getArgb(this)),
                surfaceVariant = HarmonixColors.ObsidianSurfaceVariant,
                onSurfaceVariant = Color(mdc.onSurfaceVariant().getArgb(this)),
                surfaceTint = Color(mdc.primary().getArgb(this)),
                inverseSurface = Color(mdc.inverseSurface().getArgb(this)),
                inverseOnSurface = Color(mdc.inverseOnSurface().getArgb(this)),
                error = Color(mdc.error().getArgb(this)),
                onError = Color(mdc.onError().getArgb(this)),
                errorContainer = Color(mdc.errorContainer().getArgb(this)),
                onErrorContainer = Color(mdc.onErrorContainer().getArgb(this)),
                outline = Color(mdc.outline().getArgb(this)),
                outlineVariant = Color(mdc.outlineVariant().getArgb(this)),
                scrim = Color.Black,
                surfaceBright = HarmonixColors.ObsidianSurfaceBright,
                surfaceContainer = HarmonixColors.ObsidianContainer,
                surfaceContainerHigh = HarmonixColors.ObsidianContainerHigh,
                surfaceContainerHighest = HarmonixColors.ObsidianContainerHighest,
                surfaceContainerLow = HarmonixColors.ObsidianContainerLow,
                surfaceContainerLowest = HarmonixColors.ObsidianContainerLowest,
                surfaceDim = HarmonixColors.ObsidianSurfaceDim,
            )
        } else {
            ColorScheme(
                primary = Color(mdc.primary().getArgb(this)),
                onPrimary = Color(mdc.onPrimary().getArgb(this)),
                primaryContainer = Color(mdc.primaryContainer().getArgb(this)),
                onPrimaryContainer = Color(mdc.onPrimaryContainer().getArgb(this)),
                inversePrimary = Color(mdc.inversePrimary().getArgb(this)),
                secondary = Color(mdc.secondary().getArgb(this)),
                onSecondary = Color(mdc.onSecondary().getArgb(this)),
                secondaryContainer = Color(mdc.secondaryContainer().getArgb(this)),
                onSecondaryContainer = Color(mdc.onSecondaryContainer().getArgb(this)),
                tertiary = Color(mdc.tertiary().getArgb(this)),
                onTertiary = Color(mdc.onTertiary().getArgb(this)),
                tertiaryContainer = Color(mdc.tertiaryContainer().getArgb(this)),
                onTertiaryContainer = Color(mdc.onTertiaryContainer().getArgb(this)),
                background = Color(mdc.background().getArgb(this)),
                onBackground = Color(mdc.onBackground().getArgb(this)),
                surface = Color(mdc.surface().getArgb(this)),
                onSurface = Color(mdc.onSurface().getArgb(this)),
                surfaceVariant = Color(mdc.surfaceVariant().getArgb(this)),
                onSurfaceVariant = Color(mdc.onSurfaceVariant().getArgb(this)),
                surfaceTint = Color(mdc.primary().getArgb(this)),
                inverseSurface = Color(mdc.inverseSurface().getArgb(this)),
                inverseOnSurface = Color(mdc.inverseOnSurface().getArgb(this)),
                error = Color(mdc.error().getArgb(this)),
                onError = Color(mdc.onError().getArgb(this)),
                errorContainer = Color(mdc.errorContainer().getArgb(this)),
                onErrorContainer = Color(mdc.onErrorContainer().getArgb(this)),
                outline = Color(mdc.outline().getArgb(this)),
                outlineVariant = Color(mdc.outlineVariant().getArgb(this)),
                scrim = Color.Black,
                surfaceBright = Color(mdc.surfaceBright().getArgb(this)),
                surfaceContainer = Color(mdc.surfaceContainer().getArgb(this)),
                surfaceContainerHigh = Color(mdc.surfaceContainerHigh().getArgb(this)),
                surfaceContainerHighest = Color(mdc.surfaceContainerHighest().getArgb(this)),
                surfaceContainerLow = Color(mdc.surfaceContainerLow().getArgb(this)),
                surfaceContainerLowest = Color(mdc.surfaceContainerLowest().getArgb(this)),
                surfaceDim = Color(mdc.surfaceDim().getArgb(this)),
            )
        }
    }

    private fun generateDynamicScheme(
        seedHex: String,
        isDark: Boolean,
    ): DynamicScheme {
        val argb = parseColor(seedHex)
        if (isAchromatic(seedHex)) {
            val greyHct = Hct.fromInt(argb)
            return DynamicScheme(
                greyHct, Variant.NEUTRAL, isDark, 0.0,
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
            )
        }
        val hct = Hct.fromInt(argb)
        val baseScheme = SchemeNeutral(hct, isDark, 0.0)
        // Clamp primary chroma (8..16) to keep vibrant artwork elegant and readable
        val priChroma = hct.chroma.coerceIn(8.0, 16.0)
        val priPalette = TonalPalette.fromHueAndChroma(hct.hue, priChroma)

        return DynamicScheme(
            baseScheme.sourceColorHct,
            baseScheme.variant,
            baseScheme.isDark,
            baseScheme.contrastLevel,
            priPalette,
            baseScheme.secondaryPalette,
            baseScheme.tertiaryPalette,
            baseScheme.neutralPalette,
            baseScheme.neutralVariantPalette,
        )
    }

    fun applyAmoledTheme(scheme: ColorScheme): ColorScheme = scheme.copy(
        background = HarmonixColors.AmoledBlack,
        surface = HarmonixColors.AmoledBlack,
        surfaceDim = HarmonixColors.AmoledBlack,
        surfaceContainerLowest = HarmonixColors.AmoledBlack,
        surfaceContainerLow = HarmonixColors.AmoledContainerLow,
        surfaceContainer = HarmonixColors.AmoledContainer,
        surfaceContainerHigh = HarmonixColors.AmoledContainerHigh,
        surfaceContainerHighest = HarmonixColors.AmoledContainerHighest,
        surfaceVariant = HarmonixColors.AmoledSurfaceVariant,
        surfaceBright = HarmonixColors.AmoledSurfaceBright,
        inverseSurface = HarmonixColors.AmoledContainerHighest,
        inverseOnSurface = Color.White,
    )

    fun buildDarkScheme(hex: String, amoled: Boolean = false): ColorScheme {
        val darkScheme = generateDynamicScheme(hex, isDark = true).toComposeColorScheme()
        return if (amoled) applyAmoledTheme(darkScheme) else darkScheme
    }

    fun buildLightScheme(hex: String): ColorScheme =
        generateDynamicScheme(hex, isDark = false).toComposeColorScheme()

    fun buildArtworkSchemes(seed: String, amoled: Boolean): Pair<ColorScheme, ColorScheme> {
        val dark = buildDarkScheme(seed, amoled)
        val light = buildLightScheme(seed)
        return dark to light
    }

    /** LastWave Signature Dark Scheme (Electric Lime + Deep Obsidian Teal) */
    fun buildLastWaveDarkScheme(amoled: Boolean = false): ColorScheme {
        val brandLime = HarmonixColors.LastWaveBrandLime
        val darkTeal = HarmonixColors.LastWaveDarkTeal
        val deepTeal = HarmonixColors.LastWaveDeepTeal

        val bg = if (amoled) Color.Black else deepTeal
        val surf = if (amoled) Color.Black else darkTeal
        val surfLow = if (amoled) Color.Black else Color(0xFF011E22)
        val surfLowest = if (amoled) Color.Black else Color(0xFF001214)

        return darkColorScheme(
            primary = brandLime,
            onPrimary = darkTeal,
            primaryContainer = Color(0xFF063E45),
            onPrimaryContainer = Color(0xFFD6FF38),
            secondary = Color(0xFF38E5B7),
            onSecondary = darkTeal,
            secondaryContainer = Color(0xFF06474F),
            onSecondaryContainer = Color(0xFF67F8D8),
            tertiary = Color(0xFFA6FF38),
            onTertiary = Color(0xFF1B3800),
            tertiaryContainer = Color(0xFF0C464C),
            onTertiaryContainer = brandLime,
            background = bg,
            onBackground = Color(0xFFE4F8F8),
            surface = surf,
            onSurface = Color(0xFFE4F8F8),
            surfaceContainer = if (amoled) HarmonixColors.AmoledContainer else Color(0xFF02272C),
            surfaceContainerHigh = if (amoled) HarmonixColors.AmoledContainerHigh else Color(0xFF04333A),
            surfaceContainerHighest = if (amoled) HarmonixColors.AmoledContainerHighest else Color(0xFF073F47),
            surfaceContainerLow = surfLow,
            surfaceContainerLowest = surfLowest,
            surfaceVariant = if (amoled) HarmonixColors.AmoledSurfaceVariant else Color(0xFF063B42),
            onSurfaceVariant = Color(0xFFA1CACE),
            outline = Color(0xFF23656E),
            outlineVariant = Color(0xFF0A444C),
            scrim = Color.Black,
        )
    }

    fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }
}
