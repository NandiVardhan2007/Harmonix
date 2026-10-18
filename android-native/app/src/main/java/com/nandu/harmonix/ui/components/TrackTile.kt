package com.nandu.harmonix.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.library.LibraryViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.ui.theme.SpotifyType

/**
 * The shared track row. Direct port of `lib/widgets/track_tile.dart`.
 *
 * Behaviour preserved:
 * - Tap → play [track] with [queue] (defaults to the single track) starting at [index].
 * - Long-press / ⋮ → open the shared options sheet (via [LocalTrackSheets]).
 * - Heart → toggle like; filled accent when liked (watched on **id only**, as Flutter).
 * - [showIndex] → leading number, replaced by an equalizer glyph when this is the
 *   current + playing track.
 * - Current track gets an accent-tinted highlighted card (Flutter used the extracted
 *   dominant colour; Stage 5 uses the accent — real Palette extraction is a later pass).
 *
 * Gestures:
 * - Swipe right (start→end) → **Play next** (insert after the current track). Row snaps back.
 * - Swipe left (end→start) → **Remove** when [onRemove] is supplied (dismisses the row),
 *   otherwise **Add to queue** (row snaps back).
 * - Long-press / ⋮ → options sheet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackTile(
    track: Track,
    modifier: Modifier = Modifier,
    queue: List<Track>? = null,
    index: Int = 0,
    showIndex: Boolean = false,
    onRemove: (() -> Unit)? = null,
    library: LibraryViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    downloadVm: com.nandu.harmonix.ui.downloads.DownloadViewModel = hiltViewModel(),
) {
    val liked by library.liked.collectAsStateWithLifecycle()
    val isDownloaded by remember(downloadVm, track.id) {
        downloadVm.downloads.map { it.containsKey(track.id) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = downloadVm.isDownloaded(track.id))

    val isDownloading by remember(downloadVm, track.id) {
        downloadVm.activeIds.map { it.contains(track.id) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = downloadVm.isDownloading(track.id))

    // Subscribe only to THIS row's (isCurrent, isPlaying) rather than the whole player
    // state, so a play/pause or track change recomposes just the affected row(s), not
    // every visible tile. distinctUntilChanged collapses all unrelated state emissions.
    val currentPlaying by remember(player, track.id) {
        player.state
            .map { st -> (st.current?.id == track.id) to (st.current?.id == track.id && st.isPlaying) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false to false)

    // Memoize the O(n) liked scan so it only reruns when the liked set or this track
    // changes — not on every unrelated player-state recomposition.
    val isLiked = remember(liked, track.id) { liked.any { it.id == track.id } } // id-only, matches Flutter watch
    val isCurrent = currentPlaying.first
    val isPlaying = currentPlaying.second
    val highlight = HarmonixColors.Accent
    val sheets = LocalTrackSheets.current
    val haptic = LocalHapticFeedback.current

    val durStr = track.durationMs?.takeIf { it > 0 }?.let {
        val totalSec = (it / 1000)
        "${totalSec / 60}:${(totalSec % 60).toString().padStart(2, '0')}"
    }.orEmpty()

    val snackbar = LocalSnackbar.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    // Swipe right → Play next. Snap back (return false).
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    player.playNext(track)
                    snackbar("Playing next: ${track.title}")
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (onRemove != null) {
                        // Swipe left → Remove. Let the row dismiss; the list drops it.
                        onRemove()
                        true
                    } else {
                        // No remove handler → Add to queue. Snap back.
                        player.addToQueue(track)
                        snackbar("Added to queue")
                        false
                    }
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = { SwipeBackground(dismissState.dismissDirection, canRemove = onRemove != null) },
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(HarmonixColors.Background)
            .padding(horizontal = AppSpacing.sm, vertical = 2.dp)
            .clip(RoundedCornerShape(AppRadius.sm))
            .background(
                if (isCurrent) HarmonixColors.Gray15
                else androidx.compose.ui.graphics.Color.Transparent,
            )
            .then(
                if (isCurrent) Modifier.border(1.dp, highlight.copy(alpha = 0.35f), RoundedCornerShape(AppRadius.sm))
                else Modifier,
            )
            .combinedClickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    player.playQueue(queue ?: listOf(track), index)
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    sheets.showOptions(track, onRemove)
                },
            )
            .padding(horizontal = AppSpacing.sm, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showIndex) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                if (isCurrent && isPlaying) {
                    Icon(Icons.Rounded.Equalizer, null, tint = highlight, modifier = Modifier.size(16.dp))
                } else {
                    Text(
                        "${index + 1}",
                        color = HarmonixColors.Gray70,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.xs))
        }

        CoverImage(url = track.imageUrl, modifier = Modifier.size(48.dp), radius = AppRadius.xs)

        Spacer(Modifier.width(AppSpacing.sm))

        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) highlight else HarmonixColors.White,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = SpotifyType.Subhead.copy(fontSize = 15.sp),
            )
            Spacer(Modifier.size(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = HarmonixColors.AccentBright,
                    )
                    Spacer(Modifier.width(4.dp))
                } else if (isDownloaded) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Downloaded",
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = track.artist.ifBlank { "Unknown Artist" },
                    color = HarmonixColors.Gray70,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = SpotifyType.Body2,
                )
            }
        }

        if (durStr.isNotEmpty()) {
            Spacer(Modifier.width(AppSpacing.sm))
            Text(
                durStr,
                color = HarmonixColors.Subtle,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
        }

        // Heart pops with a spring the moment a song is liked (no pop on unlike, and no
        // pop when an already-liked row merely scrolls back into view).
        val likePop = remember { Animatable(1f) }
        var wasLiked by remember { mutableStateOf(isLiked) }
        LaunchedEffect(isLiked) {
            if (isLiked && !wasLiked) {
                likePop.snapTo(0.6f)
                likePop.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMedium))
            }
            wasLiked = isLiked
        }
        IconButton(onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            library.toggleLike(track)
        }) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) HarmonixColors.Accent else HarmonixColors.Subtle,
                modifier = Modifier.graphicsLayer { scaleX = likePop.value; scaleY = likePop.value },
            )
        }

        IconButton(onClick = { sheets.showOptions(track, onRemove) }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = HarmonixColors.Subtle)
        }
    }
    }
}

/** Colored reveal shown behind a [TrackTile] as it is swiped. */
@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue, canRemove: Boolean) {
    val (color, icon, label, alignment) = when (direction) {
        SwipeToDismissBoxValue.StartToEnd ->
            SwipeReveal(HarmonixColors.Accent, Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", Alignment.CenterStart)
        SwipeToDismissBoxValue.EndToStart ->
            if (canRemove) SwipeReveal(HarmonixColors.Accent, Icons.Rounded.DeleteSweep, "Remove", Alignment.CenterEnd)
            else SwipeReveal(HarmonixColors.SurfaceHi, Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", Alignment.CenterEnd)
        SwipeToDismissBoxValue.Settled ->
            SwipeReveal(HarmonixColors.Background, Icons.AutoMirrored.Rounded.QueueMusic, "", Alignment.CenterStart)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.md, vertical = 4.dp)
            .clip(RoundedCornerShape(AppRadius.md))
            .background(color.copy(alpha = 0.22f))
            .padding(horizontal = AppSpacing.lg),
        contentAlignment = alignment,
    ) {
        if (label.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                Text(label, color = color, fontWeight = FontWeight.SemiBold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Tuple for [SwipeBackground] reveal styling. */
private data class SwipeReveal(
    val color: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val alignment: Alignment,
)
