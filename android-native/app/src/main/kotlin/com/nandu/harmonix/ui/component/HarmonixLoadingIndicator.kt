package com.nandu.harmonix.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.R
import kotlinx.coroutines.delay

/**
 * Custom Harmonix loading indicator: a smooth glowing sweep ring around the Harmonix icon
 * (for standard/large loaders) or a subtle pulsing core (for compact inline spinners).
 */
@Composable
fun HarmonixLoadingIndicator(
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  strokeWidth: Dp = 3.dp,
  trackColor: Color = color.copy(alpha = 0.14f),
  showIcon: Boolean = true,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "harmonixLoading")

  val rotation by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1050, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "ringRotation",
    )

  val sweepAngle by
    infiniteTransition.animateFloat(
      initialValue = 72f,
      targetValue = 252f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "ringSweep",
    )

  val pulseProgress by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "innerPulse",
    )

  Box(
    modifier = modifier.defaultMinSize(minWidth = 36.dp, minHeight = 36.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = strokeWidth.toPx()
      val inset = strokePx / 2f
      val arcSize = Size(width = size.width - strokePx, height = size.height - strokePx)
      val topLeft = Offset(inset, inset)
      val center = Offset(size.width / 2f, size.height / 2f)

      // Subtle outer track ring
      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx),
      )

      // Fallback inner pulse dot for compact button spinners
      val minDim = size.minDimension
      if (!showIcon && minDim >= 20.dp.toPx()) {
        val coreRadius = (minDim * 0.14f) * (0.78f + 0.22f * pulseProgress)
        drawCircle(
          color = color.copy(alpha = 0.18f * pulseProgress),
          radius = coreRadius * 1.6f,
          center = center,
        )
        drawCircle(
          color = color.copy(alpha = 0.55f + 0.35f * pulseProgress),
          radius = coreRadius,
          center = center,
        )
      }

      // Rotating glowing sweep arc
      rotate(degrees = rotation, pivot = center) {
        val sweepBrush =
          Brush.sweepGradient(
            0.0f to Color.Transparent,
            (sweepAngle / 360f) * 0.45f to color.copy(alpha = 0.35f),
            (sweepAngle / 360f) to color,
            1.0f to Color.Transparent,
            center = center,
          )

        drawArc(
          brush = sweepBrush,
          startAngle = 0f,
          sweepAngle = sweepAngle,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx * 1.8f, cap = StrokeCap.Round),
          alpha = 0.25f,
        )

        drawArc(
          brush = sweepBrush,
          startAngle = 0f,
          sweepAngle = sweepAngle,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
      }
    }

    if (showIcon) {
      val iconScale = 0.90f + 0.10f * pulseProgress
      Image(
        painter = painterResource(id = R.drawable.ic_launcher_nobg),
        contentDescription = null,
        modifier =
          Modifier.fillMaxSize(0.54f).graphicsLayer {
            scaleX = iconScale
            scaleY = iconScale
            alpha = 0.85f + 0.15f * pulseProgress
          },
      )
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

/**
 * Animated launch/loading screen overlay showcasing the Harmonix icon inside a glowing
 * orbital ring before smoothly revealing the app.
 */
@Composable
fun HarmonixSplashOverlay(modifier: Modifier = Modifier) {
  var visible by remember { mutableStateOf(true) }
  var entered by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    entered = true
    delay(750L)
    visible = false
  }

  val iconScale by
    animateFloatAsState(
      targetValue = if (entered) 1f else 0.78f,
      animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 260f),
      label = "splashIconScale",
    )

  AnimatedVisibility(
    visible = visible,
    exit = fadeOut(animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)),
    modifier = modifier,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Box(
          modifier =
            Modifier.size(116.dp).graphicsLayer {
              scaleX = iconScale
              scaleY = iconScale
            },
          contentAlignment = Alignment.Center,
        ) {
          HarmonixLoadingIndicator(
            modifier = Modifier.size(116.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 3.5.dp,
            showIcon = false,
          )
          Image(
            painter = painterResource(id = R.drawable.ic_launcher_nobg),
            contentDescription = "Harmonix",
            modifier = Modifier.size(64.dp).clip(CircleShape),
          )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
          text = "Harmonix",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.5.sp,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }
    }
  }
}
