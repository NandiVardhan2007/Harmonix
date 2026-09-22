package com.nandu.harmonix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.HarmonixColors
import java.io.File

/**
 * Album-art image. Ports `lib/widgets/cover.dart`: a rounded square that shows a
 * gradient placeholder (SurfaceAlt→SurfaceHi with a music-note glyph) while loading,
 * on error, or when [url] is null/blank. Supports both http(s) URLs and local file
 * paths (downloaded artwork), matching the Flutter widget.
 *
 * Size is driven by [modifier] — callers apply `.size(140.dp)` or
 * `.aspectRatio(1f).fillMaxWidth()`. The placeholder glyph scales with the box: 36dp
 * when the tile is larger than ~64dp, else 24dp (same threshold as Flutter).
 */
@Composable
fun CoverImage(
    url: String?,
    modifier: Modifier = Modifier,
    radius: androidx.compose.ui.unit.Dp = AppRadius.sm,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val shape = RoundedCornerShape(radius)
    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(HarmonixColors.SurfaceAlt, HarmonixColors.SurfaceHi),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val glyphSize = if (maxWidth > 64.dp) 36.dp else 24.dp

        val placeholder: @Composable () -> Unit = {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = HarmonixColors.Faint,
                modifier = Modifier.size(glyphSize),
            )
        }

        // Placeholder glyph always sits behind the artwork; the image fades in over it.
        // Using AsyncImage (not SubcomposeAsyncImage) avoids per-item subcomposition,
        // which is the main source of lazy-list scroll jank when many covers are on screen.
        placeholder()

        if (!url.isNullOrEmpty()) {
            // Network URL, SAF content:// document (Coil parses the string), or on-disk File.
            val model = if (url.startsWith("http") || url.startsWith("content://")) url else File(url)
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(model)
                    .crossfade(120)
                    .build(),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
