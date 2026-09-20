package com.nandu.harmonix.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Harmonix color tokens — the YouTube Music palette, ported 1:1 from the Flutter
 * app's `lib/theme/app_theme.dart`.
 *
 * Pure-black canvas, monochrome white text, YouTube red used *sparingly* for
 * active/playback states. Color otherwise comes from real album artwork, not chrome.
 */
object HarmonixColors {
    // Dark base — pure black canvas + near-black greys
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF0F0F0F)      // near-black cards
    val SurfaceHi = Color(0xFF212121)    // chips / fields
    val SurfaceAlt = Color(0xFF1A1A1A)   // sheets
    val SurfaceElevated = Color(0xFF2A2A2A) // menus
    val SurfaceJet = Color(0xFF141414)
    val SurfaceObsidian = Color(0xFF0D0D0D)

    // Accent — YouTube Music red (primary), used sparingly
    val Accent = Color(0xFFFF0033)
    val AccentWarm = Color(0xFFFF4E45)
    val AccentBright = Color(0xFFFF5252)
    val AccentDeep = Color(0xFFCC0022) // pressed

    // Neutrals
    val White = Color(0xFFFFFFFF)
    val White70 = Color(0xFFD4D4D8)
    val White40 = Color(0x66D4D4D8)
    val Subtle = Color(0xFFA1A1AA)
    val Faint = Color(0xFF71717A)
    val Border = Color(0x1AFFFFFF)

    // Secondary hues (for user-selectable alt accents + semantics)
    val Cyan = Color(0xFF3EA6FF)     // smartBlue
    val Violet = Color(0xFFB388FF)
    val Amber = Color(0xFFFFB300)
    val Rose = Color(0xFFFF375F)
    val Pearl = Color(0xFFF1F1F1)
    val Gold = Color(0xFFFFD54F)
    val Emerald = Color(0xFF2BD576) // semantic success / download / AI badge — NOT accent

    // Brand
    val BrandYouTube = Color(0xFFFF0000)

    // Light palette (kept for optional light mode parity)
    val LightBackground = Color(0xFFF9FAFB)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceAlt = Color(0xFFF3F4F6)
    val LightTextPrimary = Color(0xFF111827)
    val LightTextSecondary = Color(0xFF4B5563)
    val LightTextFaint = Color(0xFF9CA3AF)
}

/**
 * User-selectable accent (settings). Index 0 = YouTube red (default);
 * 1..5 are supporting colors. Mirrors `AppTheme.accentFor(int)`.
 */
fun accentFor(index: Int): Color = when (index) {
    1 -> HarmonixColors.Cyan
    2 -> HarmonixColors.Emerald
    3 -> HarmonixColors.Amber
    4 -> HarmonixColors.Rose
    5 -> HarmonixColors.Pearl
    else -> HarmonixColors.Accent
}
