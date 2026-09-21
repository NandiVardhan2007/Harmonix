package com.nandu.harmonix.ui.components

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Whether the user has asked the system to minimise animations. True when the global
 * animator duration scale is 0 (Developer Options "Animator duration scale = off", or the
 * accessibility "Remove animations" toggle). Components read this to fall back to instant
 * state changes — the accessibility equivalent of `prefers-reduced-motion`.
 *
 * Defaults to false so previews and non-provided trees animate normally.
 */
val LocalReducedMotion = compositionLocalOf { false }

/** Reads the current system animator duration scale; returns true when animations are off. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}
