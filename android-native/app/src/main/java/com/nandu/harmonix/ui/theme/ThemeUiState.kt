package com.nandu.harmonix.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class AccentMode(val storageValue: String) {
    MANUAL("manual"),
    DYNAMIC("dynamic"),
    MONOCHROME("monochrome");
    companion object {
        fun fromStorage(value: String?): AccentMode = entries.firstOrNull { it.storageValue == value } ?: MANUAL
    }
}

enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");
    companion object {
        fun fromStorage(value: String?): ThemeMode = entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

data class ThemeUiState(
    val darkColorScheme: ColorScheme = darkColorScheme(
        primary = Color(0xFFE50914),
        secondary = Color(0xFFE50914),
        background = Color(0xFF0C0C0E),
        surface = Color(0xFF0C0C0E),
    ),
    val lightColorScheme: ColorScheme = lightColorScheme(
        primary = Color(0xFFE50914),
        secondary = Color(0xFFE50914),
    ),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val colorScheme: ColorScheme = darkColorScheme,
    val amoled: Boolean = false,
    val mode: AccentMode = AccentMode.MANUAL,
    val accentColorHex: String = "#E50914",
    val useCustomFont: Boolean = true,
    val useBoldFont: Boolean = false,
    val liquidGlass: Boolean = true,
    val md3NavBar: Boolean = false,
    val hideNavTabs: Boolean = false,
    val uiHaptics: Boolean = true,
    val isNowPlayingThemed: Boolean = false,
    val isHarmonixTheme: Boolean = true,
    val isLastWaveTheme: Boolean = false,
    val useLegacyColors: Boolean = false,
)
