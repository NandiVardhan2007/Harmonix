package com.nandu.harmonix.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nandu.harmonix.R

/** Five equalizer bars share one animation clock at every indicator size. */
@Composable
fun HarmonixLoadingIndicator(
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  strokeWidth: Dp = 3.dp,
  trackColor: Color = color.copy(alpha = 0.14f),
  showIcon: Boolean = true,
) {
  val playTint = MaterialTheme.colorScheme.surface
  val phase = rememberInfiniteTransition(label = "waveform").animateFloat(
    initialValue = 0f,
    targetValue = (2 * Math.PI).toFloat(),
    animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
    label = "wave phase",
  )
  Canvas(modifier.defaultMinSize(36.dp, 36.dp).progressSemantics()) {
    val span = size.minDimension
    val width = (span * 0.08f + strokeWidth.toPx() * 0.3f).coerceAtMost(span * 0.13f)
    repeat(5) { index ->
      val x = center.x + (index - 2) * span * 0.17f
      val amplitude = 0.22f + 0.11f * kotlin.math.cos(phase.value - index * 1.18f)
      fun bar(height: Float, tint: Color) {
        drawLine(tint, Offset(x, center.y - height), Offset(x, center.y + height), width, StrokeCap.Round)
      }
      bar(span * 0.34f, trackColor)
      bar(span * amplitude, color)
    }
    if (showIcon) {
      val radius = span * 0.15f
      drawCircle(color, radius, center)
      val play = androidx.compose.ui.graphics.Path().apply {
        moveTo(center.x - radius * 0.32f, center.y - radius * 0.55f)
        lineTo(center.x + radius * 0.57f, center.y)
        lineTo(center.x - radius * 0.32f, center.y + radius * 0.55f)
        close()
      }
      drawPath(play, playTint)
    }
  }
}

/**
 * Determinate variant of [HarmonixLoadingIndicator] for download/upload progress rings.
 */
@Composable
fun HarmonixLoadingIndicator(
  progress: () -> Float,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  strokeWidth: Dp = 3.dp,
  trackColor: Color = color.copy(alpha = 0.16f),
) {
  val clampedProgress = progress().coerceIn(0f, 1f)
  Canvas(modifier = modifier.defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)) {
    val strokePx = strokeWidth.toPx()
    val inset = strokePx / 2f
    val arcSize = Size(width = size.width - strokePx, height = size.height - strokePx)
    val topLeft = Offset(inset, inset)

    drawArc(
      color = trackColor,
      startAngle = 0f,
      sweepAngle = 360f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokePx),
    )

    if (clampedProgress > 0f) {
      drawArc(
        color = color.copy(alpha = 0.22f),
        startAngle = -90f,
        sweepAngle = 360f * clampedProgress,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx * 1.7f, cap = StrokeCap.Round),
      )
      drawArc(
        color = color,
        startAngle = -90f,
        sweepAngle = 360f * clampedProgress,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
    }
  }
}

/**
 * Custom Apple-inspired pull-to-refresh indicator backed by [HarmonixLoadingIndicator].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HarmonixPullToRefreshIndicator(
  state: PullToRefreshState,
  isRefreshing: Boolean,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
) {
  val fraction = state.distanceFraction.coerceIn(0f, 1.35f)
  val visible = isRefreshing || fraction > 0.02f
  if (!visible) return

  val scale = if (isRefreshing) 1f else fraction.coerceIn(0f, 1f)
  val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
  val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

  Box(
    modifier =
      modifier
        .padding(top = 12.dp)
        .graphicsLayer {
          val offsetPx = (if (isRefreshing) 1f else fraction) * 20.dp.toPx()
          translationY = offsetPx
          scaleX = scale
          scaleY = scale
          alpha = scale
        }
        .size(44.dp)
        .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
        .background(color = surfaceColor, shape = CircleShape)
        .border(width = 1.dp, color = borderColor, shape = CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (isRefreshing) {
      HarmonixLoadingIndicator(
        modifier = Modifier.size(28.dp),
        color = color,
        strokeWidth = 2.6.dp,
        showIcon = true,
      )
    } else {
      HarmonixLoadingIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = Modifier.size(28.dp),
        color = color,
        strokeWidth = 2.6.dp,
      )
    }
  }
}

/** A single wave settles beneath the mark as the first screen appears. */
@Composable
fun HarmonixSplashOverlay(modifier: Modifier = Modifier) {
  var finished by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  if (finished) return
  val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
  LaunchedEffect(Unit) {
    reveal.animateTo(1f, tween(580, easing = LinearEasing))
    finished = true
  }
  val accent = MaterialTheme.colorScheme.primary
  Box(
    modifier.fillMaxSize().graphicsLayer {
      alpha = ((1f - reveal.value) / 0.32f).coerceIn(0f, 1f)
    }.background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Image(painterResource(R.drawable.ic_launcher_nobg), "Harmonix", Modifier.size(76.dp))
      Canvas(Modifier.size(60.dp, 26.dp)) {
        repeat(5) { index ->
          val x = size.width * (0.16f + 0.17f * index)
          val beat = kotlin.math.sin(reveal.value * 6.28f - index * 0.82f)
          val height = size.height * (0.21f + 0.13f * beat * (1f - reveal.value))
          drawLine(accent, Offset(x, center.y - height), Offset(x, center.y + height),
            size.width * 0.08f, StrokeCap.Round)
        }
      }
    }
  }
}
