package com.nandu.harmonix.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.home.Async
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Collection detail. Direct port of `collection_screen.dart`.
 *
 * The Flutter header painted a gradient from the collection's `ColorSeed`; the native
 * design language dropped per-collection colours (see [[harmonix-apple-glass-design]]),
 * so the header uses the first track's blurred artwork scrimmed to black instead — the
 * same art-forward, monochrome-chrome treatment used across the redesign.
 *
 * Actions preserved: Shuffle, Save-to-Library (creates a playlist named after the
 * collection + snackbar), and the big Play/Pause FAB that toggles when this collection
 * is already the active queue. The "Download all" action is deferred to Stage 7.
 */
@Composable
fun CollectionScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CollectionViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    library: LibraryViewModel = hiltViewModel(),
) {
    val tracksAsync by viewModel.tracks.collectAsStateWithLifecycle()
    val playerState by player.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val collection = viewModel.collection

    val title = collection?.title ?: "Collection"
    val description = collection?.description.orEmpty()
    val trackList = (tracksAsync as? Async.Data)?.value.orEmpty()
    val headerArt = trackList.firstOrNull()?.imageUrl
    val isCurrentQueue = trackList.isNotEmpty() &&
        playerState.queue.firstOrNull()?.id == trackList.first().id

    Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp),
        ) {
            // Header.
            item {
                Box(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                    if (headerArt != null) {
                        CoverImage(
                            url = headerArt,
                            modifier = Modifier.fillMaxSize().blur(40.dp),
                            radius = 0.dp,
                        )
                    }
                    // Scrim to black so the title reads and the header melds into the list.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.35f),
                                    0.6f to HarmonixColors.Background.copy(alpha = 0.6f),
                                    1f to HarmonixColors.Background,
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                    ) {
                        Text(
                            title,
                            color = HarmonixColors.White,
                            fontWeight = FontWeight.Black,
                            style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                        )
                        if (description.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                description,
                                color = HarmonixColors.Subtle,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (trackList.isNotEmpty()) {
                            Spacer(Modifier.height(AppSpacing.xs))
                            Text(
                                "${trackList.size} songs",
                                color = HarmonixColors.Faint,
                                fontWeight = FontWeight.SemiBold,
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            // Action row.
            if (trackList.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                player.playQueue(trackList, 0)
                                player.toggleShuffle()
                            }) {
                                Icon(Icons.Rounded.Shuffle, "Shuffle Play", tint = HarmonixColors.Subtle, modifier = Modifier.size(26.dp))
                            }
                            IconButton(onClick = {
                                library.createPlaylistWithTracks(title, trackList)
                                snackbar("Saved \"$title\" to Your Library!")
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save to My Library", tint = HarmonixColors.Subtle, modifier = Modifier.size(26.dp))
                            }
                        }
                        // Play / pause FAB.
                        PressableScale(
                            onTap = {
                                if (isCurrentQueue) player.togglePlay()
                                else player.playQueue(trackList, 0)
                            },
                            pressedScale = 0.9f,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(HarmonixColors.Accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isCurrentQueue && playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isCurrentQueue && playerState.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Track list / states.
            when (val t = tracksAsync) {
                is Async.Loading -> item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HarmonixColors.Accent)
                    }
                }
                is Async.Error -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Could not load tracks: ${t.message}", color = HarmonixColors.Faint)
                    }
                }
                is Async.Data -> {
                    if (t.value.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                Text("No tracks found", color = HarmonixColors.Faint)
                            }
                        }
                    } else {
                        val list = t.value
                        items(list.size, key = { "${list[it].source}:${list[it].id}:$it" }) { i ->
                            TrackTile(track = list[i], queue = list, index = i, showIndex = true)
                        }
                    }
                }
            }
        }

        // Back button overlay.
        IconButton(
            onClick = onBack,
            modifier = Modifier.padding(top = AppSpacing.xs, start = AppSpacing.xs),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, "Back", tint = HarmonixColors.White, modifier = Modifier.size(20.dp))
        }
    }
}
