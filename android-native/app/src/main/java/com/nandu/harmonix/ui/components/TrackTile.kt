package com.nandu.harmonix.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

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
 * Deferred vs Flutter: the download-state prefix on the artist line (Stage 7) and the
 * swipe-to-"Play Next"/"Remove" Dismissible. Swipe is intentionally left out for now —
 * the same actions are all reachable from the options sheet — and will be added with a
 * SwipeToDismissBox pass once the core screens are verified.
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
) {
    val liked by library.liked.collectAsStateWithLifecycle()
    val playerState by player.state.collectAsStateWithLifecycle()

    val isLiked = liked.any { it.id == track.id } // id-only, matches Flutter watch
    val isCurrent = playerState.current?.id == track.id
    val isPlaying = isCurrent && playerState.isPlaying
    val highlight = HarmonixColors.Accent
    val sheets = LocalTrackSheets.current
    val haptic = LocalHapticFeedback.current

    val durStr = track.durationMs?.takeIf { it > 0 }?.let {
        val totalSec = (it / 1000)
        "${totalSec / 60}:${(totalSec % 60).toString().padStart(2, '0')}"
    }.orEmpty()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = 4.dp)
            .clip(RoundedCornerShape(AppRadius.md))
            .background(
                if (isCurrent) highlight.copy(alpha = 0.15f)
                else HarmonixColors.SurfaceAlt.copy(alpha = 0.5f),
            )
            .then(
                if (isCurrent) Modifier.border(1.dp, highlight.copy(alpha = 0.5f), RoundedCornerShape(AppRadius.md))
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
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showIndex) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                if (isCurrent && isPlaying) {
                    Icon(Icons.Rounded.Equalizer, null, tint = highlight, modifier = Modifier.size(16.dp))
                } else {
                    Text(
                        "${index + 1}",
                        color = HarmonixColors.Subtle,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.sm))
        }

        CoverImage(url = track.imageUrl, modifier = Modifier.size(48.dp), radius = AppRadius.md)

        Spacer(Modifier.width(AppSpacing.md))

        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) highlight else HarmonixColors.White,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                text = track.artist,
                color = HarmonixColors.Subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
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

        IconButton(onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            library.toggleLike(track)
        }) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) HarmonixColors.Accent else HarmonixColors.Subtle,
            )
        }

        IconButton(onClick = { sheets.showOptions(track, onRemove) }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = HarmonixColors.Subtle)
        }
    }
}
