package com.nandu.harmonix.ui.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.components.LocalReducedMotion
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * A draggable "Up next" peek that sits directly above the mini-player. A grabber handle
 * rubber-bands up (drag or tap) to reveal the next few queued tracks without leaving the
 * current screen; tapping a row jumps to it. Collapses automatically when the track changes.
 * Renders nothing when there is nothing queued after the current track.
 */
@Composable
fun UpNextPeek(
    modifier: Modifier = Modifier,
    player: PlayerViewModel = hiltViewModel(),
) {
    val state by player.state.collectAsStateWithLifecycle()
    val start = state.index + 1
    val nextTracks = if (start in state.queue.indices) {
        state.queue.subList(start, minOf(start + MAX_PEEK, state.queue.size))
    } else {
        emptyList()
    }
    if (nextTracks.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    // Reset to collapsed whenever the current track changes.
    var expanded by rememberSaveable(state.index) { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "upNextPeek",
    )

    val rowHeight = 52.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HarmonixColors.SurfaceAlt)
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount < -DRAG_THRESHOLD && !expanded) {
                        expanded = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else if (dragAmount > DRAG_THRESHOLD && expanded) {
                        expanded = false
                    }
                }
            },
    ) {
        // Grabber + label row (tap toggles).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    expanded = !expanded
                    if (expanded) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 32.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(HarmonixColors.White40),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "Up next",
                color = HarmonixColors.White70,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Filled.KeyboardArrowUp,
                contentDescription = if (expanded) "Hide up next" else "Show up next",
                tint = HarmonixColors.White70,
                modifier = Modifier.size(20.dp).rotate(180f * progress),
            )
        }

        // Expanding list of upcoming tracks.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = rowHeight * nextTracks.size)
                .height(rowHeight * nextTracks.size * progress)
                .clipToBounds(),
        ) {
            nextTracks.forEachIndexed { i, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .clickable {
                            player.jumpToQueueIndex(start + i)
                            expanded = false
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${i + 1}",
                        color = HarmonixColors.Faint,
                        fontSize = 13.sp,
                        modifier = Modifier.width(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track.title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (track.artist.isNotBlank()) {
                            Text(
                                track.artist,
                                color = HarmonixColors.Subtle,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_PEEK = 3
private const val DRAG_THRESHOLD = 6f
