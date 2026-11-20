package com.nandu.harmonix.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Readable foreground for a given accent. A light accent (e.g. Pearl White)
 * needs dark text/icons; a darker accent needs white.
 */
fun onAccentFor(accent: Color): Color =
    if (accent.luminance() > 0.45f) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)

/**
 * Dynamic Harmonix accent color set provided through CompositionLocal.
 * Animated via animateColorAsState so theme accent transitions are silky smooth.
 */
data class HarmonixDynamicColors(
    val accent: Color = Color(0xFF1ED760),
    val accentBright: Color = Color(0xFF20E568),
    val accentDeep: Color = Color(0xFF169C46),
    val accentWarm: Color = Color(0xFF1DB954),
)

val LocalHarmonixColors = compositionLocalOf { HarmonixDynamicColors() }

/**
 * Harmonix color tokens — Spotify Encore Design System palette.
 *
 * Implements the Spotify dark-first surface hierarchy from decompiled colors.xml:
 * - Base Surface (gray_7): #121212
 * - Elevated Surface 1 (gray_10): #181818 (Cards, bottom navigation background)
 * - Elevated Surface 2 (gray_15): #282828 (Dialogs, floating mini player bar, active chips)
 * - Dividers & Borders (gray_20): #333333 (Separators, progress bar backgrounds)
 * - Subdued Controls (gray_30): #535353 (Inactive sliders, muted icons)
 * - Secondary Icons (gray_50): #7F7F7F (Inactive navigation, tertiary captions)
 * - Secondary Text (gray_70): #B3B3B3 (Artist names, album release year, track counters)
 * - Medium Emphasis Text (gray_85): #D9D9D9 (Subtitles, metadata tags)
 * - High Contrast Elements (gray_95): #F8F8F8
 * - Primary Brand Accent: #1ED760 (Spotify Green 157)
 */
object HarmonixColors {
    // Spotify Dark Surface Hierarchy (from decompiled colors.xml)
    val Gray7 = Color(0xFF121212)       // Base screen canvas
    val Gray10 = Color(0xFF181818)      // Elevated surface 1 (bottom nav, cards)
    val Gray15 = Color(0xFF282828)      // Elevated surface 2 (floating miniplayer, chips, dialogs)
    val Gray20 = Color(0xFF333333)      // Dividers, progress bar tracks
    val Gray30 = Color(0xFF535353)      // Subdued controls, unselected tracks
    val Gray50 = Color(0xFF7F7F7F)      // Inactive icons, tertiary text
    val Gray70 = Color(0xFFB3B3B3)      // Secondary text, artist names
    val Gray85 = Color(0xFFD9D9D9)      // Medium emphasis text
    val Gray95 = Color(0xFFF8F8F8)      // High contrast highlights

    // Canonical aliases matching existing usage
    val Background = Gray7
    val Surface = Gray10
    val SurfaceHi = Gray15
    val SurfaceAlt = Color(0xFF1E1E1E)
    val SurfaceElevated = Gray15
    val SurfaceJet = Color(0xFF141414)
    val SurfaceObsidian = Color(0xFF0D0D0D)
    val Card = Surface
    val CardBorder = Gray20

    // ── LastWave Deep Obsidian Elevation Tokens ─────────────────────────
    val ObsidianBackground = Color(0xFF0C0C0E)
    val ObsidianSurface = Color(0xFF0C0C0E)
    val ObsidianSurfaceDim = Color(0xFF0C0C0E)
    val ObsidianContainerLowest = Color(0xFF070709)
    val ObsidianContainerLow = Color(0xFF111113)
    val ObsidianContainer = Color(0xFF161619)
    val ObsidianContainerHigh = Color(0xFF1C1C20)
    val ObsidianContainerHighest = Color(0xFF232328)
    val ObsidianSurfaceVariant = Color(0xFF1E1E23)
    val ObsidianSurfaceBright = Color(0xFF2A2A30)

    // ── Pure AMOLED Elevation Tokens ────────────────────────────────────
    val AmoledBlack = Color(0xFF000000)
    val AmoledContainerLow = Color(0xFF070707)
    val AmoledContainer = Color(0xFF0D0D0D)
    val AmoledContainerHigh = Color(0xFF141414)
    val AmoledContainerHighest = Color(0xFF1A1A1A)
    val AmoledSurfaceVariant = Color(0xFF141414)
    val AmoledSurfaceBright = Color(0xFF222222)

    // ── LastWave Signature & Curated Preset Accents ─────────────────────
    val LastWaveBrandLime = Color(0xFFC9FB00)
    val LastWaveDarkTeal = Color(0xFF012226)
    val LastWaveDeepTeal = Color(0xFF01181B)
    val PresetCrimson = Color(0xFFE03030)
    val PresetViolet = Color(0xFF7C4DFF)
    val PresetOcean = Color(0xFF2196C6)
    val PresetSage = Color(0xFF6B9E6B)
    val PresetAmber = Color(0xFFE0A030)
    val PresetRose = Color(0xFFE0507A)

    // Spotify Brand Accent (Spotify Green 157)
    val SpotifyGreen = Color(0xFF1ED760)
    val SpotifyGreenDark = Color(0xFF169C46) // pressed state

    // Dynamic user-selected theme accent with smooth animated transitions
    val Accent: Color
        @Composable
        get() = LocalHarmonixColors.current.accent

    val AccentWarm: Color
        @Composable
        get() = LocalHarmonixColors.current.accentWarm

    val AccentBright: Color
        @Composable
        get() = LocalHarmonixColors.current.accentBright

    val AccentDeep: Color
        @Composable
        get() = LocalHarmonixColors.current.accentDeep

    val OnAccent: Color
        @Composable
        get() = onAccentFor(Accent)

    // Legacy YouTube Music Red (accessible via settings accent index 1)
    val YouTubeRed = Color(0xFFFF0033)

    // Neutrals
    val White = Color(0xFFFFFFFF)
    val White85 = Gray85
    val White70 = Gray70
    val White40 = Color(0x66B3B3B3)
    val Subtle = Gray70
    val Faint = Gray50
    val Border = Color(0x1FFFFFFF)
    val Divider = Gray20

    // Spotify Encore Curated Face & Genre Palette (from decompiled colors.xml & design system)
    val EncoreAzure = Color(0xFF509BF5)           // Pop, Dance, Electronic
    val EncoreElectricSeafoam = Color(0xFF19E68C) // Fresh Finds, Indie, Discover Weekly
    val EncoreOrange = Color(0xFFFF6437)          // Hip-Hop, Workout, Motivation
    val EncoreSalmon = Color(0xFFF573A0)          // Chill, Acoustic, R&B
    val EncoreLavender = Color(0xFFB49BC8)        // Sleep, Focus, Ambient
    val EncoreBrown = Color(0xFFC87D55)           // Country, Folk, Rock
    val EncorePurple = Color(0xFF8D67AB)          // Deep Focus, Chillout
    val EncoreRed = Color(0xFFE91429)             // Rock, Metal
    val EncoreWarmYellow = Color(0xFFBA5D07)      // Acoustic, Singer-Songwriter
    val EncoreHotPink = Color(0xFFE8115B)         // Pop, Dancehall
    val EncoreDeepGreen = Color(0xFF148A08)       // Afro, Reggae
    val EncoreFallback = Gray15                   // Standard Fallback Gradient Base

    // Secondary hues (for selectable accents)
    val Cyan = Color(0xFF3EA6FF)
    val Violet = EncorePurple
    val Amber = Color(0xFFFFB300)
    val Rose = EncoreSalmon
    val Pearl = Color(0xFFF1F1F1)
    val Gold = Color(0xFFFFD54F)
    val Emerald = EncoreElectricSeafoam

    // Brand
    val BrandSpotify = SpotifyGreen
    val BrandYouTube = Color(0xFFFF0000)

    // Light palette (for optional light mode parity)
    val LightBackground = Color(0xFFF9FAFB)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceAlt = Color(0xFFF3F4F6)
    val LightTextPrimary = Color(0xFF111827)
    val LightTextSecondary = Color(0xFF4B5563)
    val LightTextFaint = Color(0xFF9CA3AF)
}

/**
 * User-selectable accent (settings).
 * Index 0 = Spotify Green (default Spotify brand);
 * Index 1 = YouTube Red;
 * Index 2 = Cyan;
 * Index 3 = Seafoam (Encore Electric Seafoam);
 * Index 4 = Orange (Encore Orange);
 * Index 5 = Salmon (Encore Salmon);
 * Index 6 = Lavender (Encore Lavender);
 * Index 7 = Pearl;
 * Index 8 = Deep Violet;
 * Index 9 = Amber Gold;
 * Index 10 = Neon Pink;
 */
fun accentFor(index: Int): Color = when (index) {
    0 -> HarmonixColors.SpotifyGreen
    1 -> HarmonixColors.YouTubeRed
    2 -> HarmonixColors.Cyan
    3 -> HarmonixColors.EncoreElectricSeafoam
    4 -> HarmonixColors.EncoreOrange
    5 -> HarmonixColors.EncoreSalmon
    6 -> HarmonixColors.EncoreLavender
    7 -> HarmonixColors.Pearl
    8 -> HarmonixColors.EncorePurple
    9 -> HarmonixColors.Amber
    10 -> HarmonixColors.EncoreHotPink
    else -> HarmonixColors.SpotifyGreen
}

fun accentBrightFor(index: Int): Color = when (index) {
    0 -> Color(0xFF20E568)
    1 -> Color(0xFFFF3355)
    2 -> Color(0xFF64B5F6)
    3 -> Color(0xFF4EEDB0)
    4 -> Color(0xFFFF8559)
    5 -> Color(0xFFF794B7)
    6 -> Color(0xFFCBB7D8)
    7 -> Color(0xFFFFFFFF)
    8 -> Color(0xFFA889C5)
    9 -> Color(0xFFFFC633)
    10 -> Color(0xFFFF3D7F)
    else -> Color(0xFF20E568)
}

fun accentDeepFor(index: Int): Color = when (index) {
    0 -> Color(0xFF169C46)
    1 -> Color(0xFFCC0029)
    2 -> Color(0xFF1976D2)
    3 -> Color(0xFF12B36D)
    4 -> Color(0xFFD84A1B)
    5 -> Color(0xFFD44B78)
    6 -> Color(0xFF7E5B99)
    7 -> Color(0xFFD1D1D1)
    8 -> Color(0xFF6F4F89)
    9 -> Color(0xFFD99700)
    10 -> Color(0xFFB80B44)
    else -> Color(0xFF169C46)
}

fun accentWarmFor(index: Int): Color = when (index) {
    0 -> Color(0xFF1DB954)
    1 -> Color(0xFFFF2244)
    2 -> Color(0xFF42A5F5)
    3 -> Color(0xFF22D988)
    4 -> Color(0xFFF55A2B)
    5 -> Color(0xFFEE6392)
    6 -> Color(0xFFA68BB8)
    7 -> Color(0xFFE5E5E5)
    8 -> Color(0xFF815B9D)
    9 -> Color(0xFFFFA000)
    10 -> Color(0xFFDB0D51)
    else -> Color(0xFF1DB954)
}
