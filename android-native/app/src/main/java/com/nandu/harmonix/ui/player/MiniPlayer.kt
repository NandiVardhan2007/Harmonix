package com.nandu.harmonix.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nandu.harmonix.ui.components.LocalReducedMotion
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Compact now-playing bar shown above the nav bar whenever a track is loaded. Ports the
 * Flutter `MiniPlayer`: solid near-black surface, square artwork, title/artist, a
 * play-pause control and skip-next, with a thin progress hairline along the top edge.
 * Tapping the body will open the full Now-Playing screen (wired in Stage 5).
 *
 * Renders nothing when there is no current track (returns early), so the caller can
 * always place it in the layout unconditionally.
 */
@Composable
fun MiniPlayer(
    modifier: Modifier = Modifier,
    onExpand: () -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val positionMs by viewModel.positionMs.collectAsStateWithLifecycle()
    val durationMs by viewModel.durationMs.collectAsStateWithLifecycle()

    val track = state.current ?: return

    val rawProgress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Glide the hairline between position ticks so it flows rather than stepping.
    val progress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 500, easing = LinearEasing),
        label = "miniProgress",
    )

    // Swipe the body left → next, right → previous (Spotify/YT Music parity). The row follows
    // the finger with damped resistance; a commit past the threshold triggers the skip.
    val reducedMotion = LocalReducedMotion.current
    var dragX by remember { mutableStateOf(0f) }
    val thresholdPx = with(LocalDensity.current) { 72.dp.toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HarmonixColors.Surface)
            .clickable(onClick = onExpand),
    ) {
        // Progress hairline (top edge).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(HarmonixColors.SurfaceHi),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(2.dp)
                    .background(HarmonixColors.Accent),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppSpacing.miniPlayerHeight)
                .graphicsLayer { translationX = if (reducedMotion) 0f else dragX }
                .pointerInput(state.hasNext, state.hasPrev) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                dragX <= -thresholdPx && state.hasNext -> viewModel.next()
                                dragX >= thresholdPx && state.hasPrev -> viewModel.previous()
                            }
                            dragX = 0f
                        },
                        onDragCancel = { dragX = 0f },
                    ) { change, delta ->
                        change.consume()
                        // Damp the follow and clamp so a disabled direction gives no travel.
                        val next = (dragX + delta * 0.5f)
                        dragX = next.coerceIn(
                            if (state.hasNext) -thresholdPx else 0f,
                            if (state.hasPrev) thresholdPx else 0f,
                        )
                    }
                }
                .padding(horizontal = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = track.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(AppRadius.sm))
                    .background(HarmonixColors.SurfaceHi),
            )

            Spacer(Modifier.width(AppSpacing.sm))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = AppSpacing.xs),
            ) {
                Text(
                    text = track.title,
                    color = HarmonixColors.White,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
                Text(
                    text = track.artist,
                    color = HarmonixColors.Subtle,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            PlayPauseButton(
                isPlaying = state.isPlaying,
                isLoading = state.isLoading || state.isBuffering,
                onClick = viewModel::togglePlay,
            )

            IconButton(
                onClick = viewModel::next,
                enabled = state.hasNext,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = if (state.hasNext) HarmonixColors.White else HarmonixColors.Faint,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayPauseButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = HarmonixColors.White,
                strokeWidth = 2.dp,
            )
        } else {
            // Play↔pause morphs with a scale+fade instead of snapping.
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    (scaleIn(spring(stiffness = Spring.StiffnessMedium)) + fadeIn()) togetherWith
                        (scaleOut(tween(120)) + fadeOut(tween(120)))
                },
                label = "miniPlayPause",
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Pause" else "Play",
                    tint = HarmonixColors.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}
