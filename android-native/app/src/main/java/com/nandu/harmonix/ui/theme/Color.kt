package com.nandu.harmonix.ui.theme

import androidx.compose.ui.graphics.Color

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

    // Spotify Brand Accent (Spotify Green 157)
    val SpotifyGreen = Color(0xFF1ED760)
    val SpotifyGreenDark = Color(0xFF169C46) // pressed state

    // Default accent is Spotify Green (index 0)
    val Accent = SpotifyGreen
    val AccentWarm = Color(0xFF1DB954)
    val AccentBright = Color(0xFF20E568)
    val AccentDeep = SpotifyGreenDark

    // Legacy YouTube Music Red (accessible via settings accent index 1)
    val YouTubeRed = Color(0xFFFF0033)

    // Neutrals
    val White = Color(0xFFFFFFFF)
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
    else -> HarmonixColors.SpotifyGreen
}
