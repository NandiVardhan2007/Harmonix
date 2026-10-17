package com.nandu.harmonix.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.unit.dp

/**
 * Spacing scale — ported from `AppSpacing` (8pt base). Note the Flutter source
 * deliberately aliases some steps (sm==md==16, lg==xl==24); kept identical here.
 */
object AppSpacing {
    val none = 0.dp
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 16.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 40.dp
    val huge = 48.dp

    // Component sizes (Spotify Encore standard)
    val touchTarget = 48.dp
    val miniPlayerHeight = 58.dp
    val miniPlayerArtSize = 48.dp
    val miniPlayerMarginHorizontal = 8.dp
    val miniPlayerMarginBottom = 6.dp
    val navBarHeight = 64.dp
    val quickTileHeight = 56.dp
    val trackTileHeight = 64.dp
}

/** Corner radii — Spotify Encore Design System standards. */
object AppRadius {
    val xs = 4.dp   // small artwork rounded corners
    val sm = 8.dp   // album art / cards / floating mini player
    val md = 16.dp  // bottom sheets (spacer_16)
    val lg = 16.dp
    val xl = 24.dp  // dialogs
    val xxl = 32.dp
    val full = 999.dp

    // Spotify Encore aliases
    val miniPlayer = 8.dp
    val card = 8.dp
    val bottomSheet = 16.dp
    val pill = 999.dp
}

/** WCAG 2.5.5 / HIG minimum touch target. */
object AppTouchTarget {
    val min = 48.dp
}

/** Motion tokens — durations (ms) + easings, ported from `AppMotion`. */
object AppMotion {
    const val fast = 150
    const val standard = 240
    const val slow = 350
    const val page = 280
    const val press = 110

    // easeOutCubic — the default arrival curve
    val curve: Easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
    // easeOutBack — post-gesture momentum only
    val springBounce: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    // easeOutQuad
    val spring: Easing = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)
    // decelerate
    val decelerate: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)
}
