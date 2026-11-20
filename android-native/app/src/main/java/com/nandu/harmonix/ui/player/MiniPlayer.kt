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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import androidx.compose.material3.MaterialTheme
import com.nandu.harmonix.ui.components.LocalReducedMotion
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.theme.LiquidGlassPreset
import com.nandu.harmonix.ui.theme.LocalLiquidGlass
import com.nandu.harmonix.ui.theme.liquidGlassChrome
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.ui.theme.SpotifyType

/**
 * Spotify Encore Floating Mini Player Bar (`now_playing_bar.xml` parity).
 *
 * Implements Spotify's iconic floating pill player bar:
 * - Floating card with 8dp horizontal margin, elevated above bottom navigation
 * - 8dp corner radius ([AppRadius.miniPlayer]) with elevation shadow
 * - 48x48dp rounded artwork with 4dp corners
 * - Single-line marquee scrolling track title in Circular Spotify bold
 * - Artist subtitle in Circular regular
 * - Inline Heart/Like toggle for instant favorite toggling
 * - Play/Pause disc with smooth morph
 * - 2dp linear progress indicator pinned along the bottom edge (#1ED760 on #333333)
 * - Horizontal swipe gesture to skip to next/previous track
 */
@Composable
fun MiniPlayer(
    modifier: Modifier = Modifier,
    onExpand: () -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
    libraryViewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val positionMs by viewModel.positionMs.collectAsStateWithLifecycle()
    val durationMs by viewModel.durationMs.collectAsStateWithLifecycle()
    val liked by libraryViewModel.liked.collectAsStateWithLifecycle()

    val track = state.current ?: return
    val isLiked = liked.any { it.id == track.id }

    val rawProgress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Smooth glide between position ticks
    val progress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 350, easing = LinearEasing),
        label = "miniProgress",
    )

    // Swipe left -> next, swipe right -> previous, swipe up -> expand
    val reducedMotion = LocalReducedMotion.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var dragX by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var dragY by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val thresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    val upThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }

    val animDragX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "miniDragX",
    )
    val animDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "miniDragY",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = AppSpacing.miniPlayerMarginHorizontal,
                vertical = AppSpacing.miniPlayerMarginBottom,
            ),
    ) {
        val miniPlayerShape = RoundedCornerShape(22.dp)
        val glass = LocalLiquidGlass.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 16.dp, shape = miniPlayerShape, spotColor = Color.Black.copy(alpha = 0.6f))
                .clip(miniPlayerShape)
                .then(
                    if (glass) Modifier.liquidGlassChrome(miniPlayerShape, glass, LiquidGlassPreset.MiniPlayer)
                    else Modifier
                )
                .background(if (glass) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f) else HarmonixColors.Gray15)
                .clickable(onClick = onExpand),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppSpacing.miniPlayerHeight)
                    .graphicsLayer {
                        translationX = if (reducedMotion) 0f else animDragX
                        translationY = if (reducedMotion) 0f else animDragY.coerceAtMost(0f) * 0.4f
                    }
                    .pointerInput(state.hasNext, state.hasPrev) {
                        detectDragGestures(
                            onDragEnd = {
                                when {
                                    dragY <= -upThresholdPx -> {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        onExpand()
                                    }
                                    dragX <= -thresholdPx && state.hasNext -> {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        viewModel.next()
                                    }
                                    dragX >= thresholdPx && state.hasPrev -> {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        viewModel.previous()
                                    }
                                }
                                dragX = 0f
                                dragY = 0f
                            },
                            onDragCancel = {
                                dragX = 0f
                                dragY = 0f
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            dragX = (dragX + dragAmount.x * 0.6f).coerceIn(
                                if (state.hasNext) -thresholdPx * 1.3f else 0f,
                                if (state.hasPrev) thresholdPx * 1.3f else 0f,
                            )
                            dragY = (dragY + dragAmount.y).coerceAtMost(0f)
                        }
                    }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 48x48dp rounded square cover art (4dp radius)
                AsyncImage(
                    model = track.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(AppRadius.xs))
                        .background(HarmonixColors.Gray20),
                )

                Spacer(Modifier.width(10.dp))

                // Title and Artist column
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                ) {
                    Text(
                        text = track.title,
                        color = HarmonixColors.White,
                        style = SpotifyType.Subhead.copy(fontSize = 14.sp),
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 2000,
                            repeatDelayMillis = 1500,
                        ),
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = track.artist.ifBlank { "Harmonix" },
                        color = HarmonixColors.Gray70,
                        style = SpotifyType.Body2.copy(fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Heart / Like Quick Action
                PressableScale(
                    onTap = { libraryViewModel.toggleLike(track) },
                    pressedScale = 0.82f,
                    haptic = false,
                ) {
                    Box(Modifier.padding(6.dp)) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) HarmonixColors.Accent else HarmonixColors.Gray70,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Play / Pause Toggle Button
                PlayPauseButton(
                    isPlaying = state.isPlaying,
                    isLoading = state.isLoading || state.isBuffering,
                    onClick = viewModel::togglePlay,
                )

                // Skip Next Button
                if (state.hasNext) {
                    IconButton(
                        onClick = viewModel::next,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = HarmonixColors.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // Pinned 2dp Progress Bar along bottom edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(HarmonixColors.Gray20),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .background(HarmonixColors.Accent),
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
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(40.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = HarmonixColors.White,
                strokeWidth = 2.dp,
            )
        } else {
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
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

