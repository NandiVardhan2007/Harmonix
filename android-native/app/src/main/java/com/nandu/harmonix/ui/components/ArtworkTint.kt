package com.nandu.harmonix.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracts one ambient tint colour from [url]'s artwork (Palette, off the main thread) and
 * animates to it when the track changes. The result is meant for a LOW-ALPHA backdrop wash
 * only — text and controls stay monochrome, per the YouTube-Music design language. This is
 * the per-artwork colour Spotify/Apple/YT Music all show, applied in a way that respects the
 * pure-black palette. Falls back to [Color.Transparent] (backdrop unchanged) when the art is
 * missing or Palette fails, so it can never make text unreadable.
 */
@Composable
fun rememberArtworkTint(url: String?): Color {
    val context = LocalContext.current
    var target by remember { mutableStateOf(Color.Transparent) }
    LaunchedEffect(url) {
        target = Color.Transparent
        val u = url?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val tint = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(u)
                    .allowHardware(false) // Palette needs a software bitmap.
                    .size(200)            // Small: colour, not detail — keeps it cheap.
                    .build()
                val bmp = (context.imageLoader.execute(request) as? SuccessResult)
                    ?.drawable?.toBitmap() ?: return@runCatching null
                val palette = Palette.from(bmp).clearFilters().generate()
                val rgb = palette.getDarkVibrantColor(0)
                    .takeIf { it != 0 }
                    ?: palette.getVibrantColor(0).takeIf { it != 0 }
                    ?: palette.getDarkMutedColor(0).takeIf { it != 0 }
                    ?: palette.getDominantColor(0)
                if (rgb == 0) null else Color(rgb)
            }.getOrNull()
        }
        if (tint != null) target = tint
    }
    val animated by animateColorAsState(targetValue = target, label = "artworkTint")
    return animated
}
