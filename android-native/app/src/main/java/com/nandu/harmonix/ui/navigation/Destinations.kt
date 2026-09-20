package com.nandu.harmonix.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The four bottom-nav tabs. Labels/icons mirror the Flutter `HarmonixNavBar`
 * (icons home/search/library/settings; labels Listen/Discover/Library/Settings).
 * Onboarding is intentionally removed — the app opens straight to [Home].
 */
enum class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Home("home", "Listen", Icons.Filled.Home, Icons.Outlined.Home),
    Search("search", "Discover", Icons.Filled.Search, Icons.Outlined.Search),
    Library("library", "Library", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    Settings("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}
