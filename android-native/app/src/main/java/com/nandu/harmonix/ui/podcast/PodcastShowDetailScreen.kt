package com.nandu.harmonix.ui.podcast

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.IconButton
import com.nandu.harmonix.data.source.FollowedPodcastShow
import com.nandu.harmonix.ui.downloads.DownloadViewModel
import com.nandu.harmonix.ui.library.FollowViewModel

/**
 * Dedicated Podcast Show Detail Screen.
 * Spotify show layout: show banner hero, publisher and category badge,
 * Follow toggle, green circular play button, and full chronological episode list.
 */
@Composable
fun PodcastShowDetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PodcastShowViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    follow: FollowViewModel = hiltViewModel(),
    downloadVm: DownloadViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val followedPodcasts by follow.podcasts.collectAsStateWithLifecycle()
    val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
    var expandedAbout by remember { mutableStateOf(false) }
    val snackbar = LocalSnackbar.current

    val isFollowed = followedPodcasts.any { it.id == viewModel.showId }

    Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
        when (val state = uiState) {
            is PodcastShowUiState.Loading -> {
                Column(Modifier.fillMaxSize()) {
                    // Top Bar with Back Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PressableScale(onTap = onBack, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = HarmonixColors.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = HarmonixColors.Accent)
                            Spacer(Modifier.height(16.dp))
                            Text("Loading podcast episodes...", color = HarmonixColors.Subtle, fontSize = 14.sp)
                        }
                    }
                }
            }

            is PodcastShowUiState.Error -> {
                Column(Modifier.fillMaxSize()) {
                    // Top Bar with Back Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PressableScale(onTap = onBack, haptic = false) {
                            Box(Modifier.padding(8.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = HarmonixColors.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        ) {
                            Text(
                                text = state.message,
                                color = HarmonixColors.Subtle,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(16.dp))
                            PressableScale(onTap = { viewModel.load() }) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(AppRadius.full))
                                        .background(HarmonixColors.SurfaceHi)
                                        .padding(horizontal = 24.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Retry", color = HarmonixColors.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }

            is PodcastShowUiState.Success -> {
                val episodes = state.episodes
                val topArt = state.showArt
                val artTint = com.nandu.harmonix.ui.components.rememberArtworkTint(topArt)

                // Ambient top backdrop wash
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to artTint.copy(alpha = 0.5f),
                                0.7f to artTint.copy(alpha = 0.15f),
                                1f to Color.Transparent,
                            ),
                        ),
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 100.dp),
                ) {
                    // Top App Bar
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PressableScale(onTap = onBack, haptic = false) {
                                Box(Modifier.padding(8.dp)) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = HarmonixColors.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Show Header Hero
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CoverImage(
                                url = topArt,
                                modifier = Modifier.size(170.dp),
                                radius = 12.dp,
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = state.showTitle,
                                color = HarmonixColors.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Harmonix Podcasts • Talk Shows",
                                color = HarmonixColors.Gray70,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(8.dp))
                            // Category Badge
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppRadius.full))
                                    .background(HarmonixColors.Gray20)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Podcasts,
                                    contentDescription = null,
                                    tint = HarmonixColors.Accent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Talk • Shows",
                                    color = HarmonixColors.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    // Action Row: Follow Toggle | Green Play Button
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PressableScale(onTap = {
                                val newFollowed = follow.toggleFollowPodcast(
                                    FollowedPodcastShow(
                                        id = viewModel.showId,
                                        title = state.showTitle,
                                        publisher = "Podcast",
                                        imageUrl = topArt,
                                        episodeCount = episodes.size,
                                    )
                                )
                                snackbar(if (newFollowed) "Following ${state.showTitle}" else "Unfollowed ${state.showTitle}")
                            }) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(AppRadius.full))
                                        .background(if (isFollowed) HarmonixColors.SurfaceHi else Color.Transparent)
                                        .border(
                                            width = 1.dp,
                                            color = if (isFollowed) HarmonixColors.Accent else HarmonixColors.Gray30,
                                            shape = RoundedCornerShape(AppRadius.full),
                                        )
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = if (isFollowed) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Follow show",
                                        tint = if (isFollowed) HarmonixColors.Accent else HarmonixColors.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isFollowed) "Following" else "Follow",
                                        color = if (isFollowed) HarmonixColors.Accent else HarmonixColors.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            // Accent Circular Play Button
                            PressableScale(
                                onTap = {
                                    if (episodes.isNotEmpty()) player.playQueue(episodes, 0)
                                },
                                pressedScale = 0.92f,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(HarmonixColors.Accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play latest",
                                        tint = Color.Black,
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                            }
                        }
                    }

                    // About Show Section
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = 8.dp)
                                .clip(RoundedCornerShape(AppRadius.md))
                                .background(HarmonixColors.Gray15)
                                .padding(14.dp),
                        ) {
                            Text(
                                text = "About this show",
                                color = HarmonixColors.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${episodes.size} episodes available. Dedicated podcast player mode with 15s skip controls and variable speed playback.",
                                color = HarmonixColors.Gray70,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                maxLines = if (expandedAbout) 10 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Episodes Section Header
                    item {
                        Text(
                            text = "All Episodes",
                            color = HarmonixColors.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            modifier = Modifier.padding(start = AppSpacing.md, top = 16.dp, bottom = 8.dp),
                        )
                    }

                    // Episode List Items
                    itemsIndexed(episodes, key = { i, it -> "${it.source}:${it.id}:$i" }) { index, episode ->
                        val isDownloaded = downloads.containsKey(episode.id)
                        EpisodeRow(
                            episode = episode,
                            index = index + 1,
                            isDownloaded = isDownloaded,
                            onPlay = { player.playQueue(episodes, index) },
                            onDownload = {
                                if (!isDownloaded) {
                                    downloadVm.download(episode)
                                    snackbar("Downloading \"${episode.title}\"")
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Track,
    index: Int,
    isDownloaded: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
) {
    PressableScale(onTap = onPlay, pressedScale = 0.96f) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(
                url = episode.imageUrl,
                modifier = Modifier.size(60.dp),
                radius = 8.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = episode.title,
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val durFormatted = episode.durationMs?.let { ms ->
                    val totalSec = ms / 1000
                    val min = totalSec / 60
                    val sec = totalSec % 60
                    "${min}m ${sec}s"
                } ?: "Podcast Episode"
                Text(
                    text = "Episode $index • $durFormatted",
                    color = HarmonixColors.Subtle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onDownload, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isDownloaded) Icons.Rounded.Check else Icons.Rounded.Download,
                    contentDescription = if (isDownloaded) "Downloaded" else "Download episode",
                    tint = if (isDownloaded) HarmonixColors.Accent else HarmonixColors.Subtle,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(HarmonixColors.Gray20),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play episode",
                    tint = HarmonixColors.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
