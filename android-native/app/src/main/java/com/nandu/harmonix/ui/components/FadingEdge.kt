package com.nandu.harmonix.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Scroll-edge effect: fades the top [height] of a scrollable's content to transparent so
 * content melts into the chrome above instead of meeting a hard line (Apple "scroll edge
 * effects, not hard dividers"). Implemented as an alpha mask (DstIn) over an offscreen
 * layer, so it works over any background without needing to match its colour.
 */
fun Modifier.topFadingEdge(height: Dp = 28.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = height.toPx().coerceAtMost(size.height)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startY = 0f,
                endY = h,
            ),
            size = Size(size.width, h),
            blendMode = BlendMode.DstIn,
        )
    }
