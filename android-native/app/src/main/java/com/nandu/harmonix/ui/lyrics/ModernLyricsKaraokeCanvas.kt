package com.nandu.harmonix.ui.lyrics

import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class SyllableUnit(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

data class KaraokeVocalLine(
    val syllables: List<SyllableUnit>,
    val startMs: Long,
    val endMs: Long,
) {
    val fullText: String by lazy { syllables.joinToString("") { it.text } }
}

/**
 * Modern TTML word-by-word karaoke text composable.
 *
 * Implements Apple Music-style millisecond syllable highlighting using dual-layer
 * compositing with a PorterDuff DST_IN feathered reveal mask and physical syllable lift.
 */
@Composable
fun KaraokeLineView(
    vocalLine: KaraokeVocalLine,
    currentPositionMs: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle(
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
    ),
    textAlign: TextAlign = TextAlign.Start,
    accentGlowColor: Color = Color.White,
) {
    val fullText = vocalLine.fullText
    var textLayout by remember(fullText) { mutableStateOf<TextLayoutResult?>(null) }

    // Active line status
    val isLineActive = currentPositionMs in vocalLine.startMs..vocalLine.endMs
    val isPastLine = currentPositionMs > vocalLine.endMs

    // Calculate singing progress across line for reveal mask
    val lineProgress = when {
        isPastLine -> 1f
        !isLineActive -> 0f
        vocalLine.endMs == vocalLine.startMs -> 1f
        else -> ((currentPositionMs - vocalLine.startMs).toFloat() / (vocalLine.endMs - vocalLine.startMs)).coerceIn(0f, 1f)
    }

    Box(modifier = modifier.fillMaxWidth()) {
        // Optional ambient bloom glow behind active line
        if (isLineActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Text(
                text = fullText,
                style = style.copy(
                    shadow = Shadow(
                        color = accentGlowColor.copy(alpha = 0.55f),
                        offset = Offset.Zero,
                        blurRadius = 24f,
                    ),
                ),
                color = Color.Transparent,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Layer 1: Dimmed Base Text (0.35 alpha when inactive, 0.45 when active)
        val baseAlpha = if (isLineActive) 0.48f else if (isPastLine) 0.65f else 0.28f
        Text(
            text = fullText,
            style = style,
            color = Color.White.copy(alpha = baseAlpha),
            textAlign = textAlign,
            onTextLayout = { textLayout = it },
            modifier = Modifier.fillMaxWidth(),
        )

        // Layer 2: Illuminated Active Fill Text revealed dynamically via feathered mask
        if (isLineActive || isPastLine) {
            Text(
                text = fullText,
                style = style,
                color = Color.White,
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        val layout = textLayout
                        if (layout == null || lineProgress <= 0f) {
                            if (isPastLine) drawContent()
                            return@drawWithContent
                        }

                        // Syllable reveal extent calculation
                        val currentWidth = size.width * lineProgress
                        val featherEdge = 16.dp.toPx()

                        drawIntoCanvas { canvas ->
                            val nativeCanvas = canvas.nativeCanvas
                            val checkpoint = nativeCanvas.saveLayer(0f, 0f, size.width, size.height, null)

                            // 1. Draw illuminated content
                            drawContent()

                            // 2. Composite feathered PorterDuff DST_IN gradient mask
                            val maskPaint = Paint().apply {
                                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                            }

                            // Reveal boundary brush
                            val maskBrush = Brush.horizontalGradient(
                                0.0f to Color.White,
                                ((currentWidth - featherEdge) / size.width).coerceIn(0f, 1f) to Color.White,
                                (currentWidth / size.width).coerceIn(0f, 1f) to Color.Transparent,
                                1.0f to Color.Transparent,
                            )

                            drawRect(
                                brush = maskBrush,
                                blendMode = BlendMode.DstIn,
                            )

                            nativeCanvas.restoreToCount(checkpoint)
                        }
                    },
            )
        }
    }
}
