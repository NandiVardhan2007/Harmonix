package com.nandu.harmonix.ui.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.SaavnSource
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Dedicated Podcast Show Detail Screen.
 * Spotify show layout: show banner hero, publisher and category badge,
 * Follow toggle, green circular play button, and full chronological episode list.
 */
@Composable
fun PodcastShowDetailScreen(
    showTitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    saavn: SaavnSource,
    player: PlayerViewModel = hiltViewModel(),
) {
    var episodes by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var isFollowed by remember { mutableStateOf(false) }
    var expandedAbout by remember { mutableStateOf(false) }
    val snackbar = LocalSnackbar.current

    LaunchedEffect(showTitle) {
        loading = true
        // Fetch up to 25 episodes/tracks for this podcast show
        val raw = saavn.search(showTitle, 25)
        // Ensure album tag indicates Podcast for the dedicated player mode
        episodes = raw.map { if (it.album.isNullOrBlank()) it.copy(album = "Podcast") else it }
        loading = false
    }

    Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HarmonixColors.SpotifyGreen)
            }
            return@Box
        }

        val topArt = episodes.firstOrNull()?.imageUrl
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
                        text = showTitle,
                        color = HarmonixColors.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Show • Podcasts & Talk",
                        color = HarmonixColors.SpotifyGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${episodes.size} episodes available",
                        color = HarmonixColors.Gray70,
                        fontSize = 12.sp,
                    )
                }
            }

            // Action Row: Follow Pill | Play All (56dp Green)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Follow pill
                    PressableScale(onTap = {
                        isFollowed = !isFollowed
                        snackbar(if (isFollowed) "Following $showTitle" else "Unfollowed")
                    }) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.full))
                                .background(if (isFollowed) HarmonixColors.Gray20 else HarmonixColors.SpotifyGreen)
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isFollowed) "Following" else "Follow",
                                color = if (isFollowed) HarmonixColors.White else Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    // Green 56dp Circular Play Button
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
                                .background(HarmonixColors.SpotifyGreen),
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

            // About Section Preview
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HarmonixColors.Gray15)
                        .clickable { expandedAbout = !expandedAbout }
                        .padding(14.dp),
                ) {
                    Column {
                        Text(
                            text = "About this show",
                            color = HarmonixColors.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Welcome to $showTitle. Listen to insightful talk discussions, stories, interviews, and deep dives on Harmonix.",
                            color = HarmonixColors.Gray70,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            maxLines = if (expandedAbout) 10 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                EpisodeRow(
                    episode = episode,
                    index = index + 1,
                    onPlay = { player.playQueue(episodes, index) },
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Track,
    index: Int,
    onPlay: () -> Unit,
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
                Text(
                    text = "Episode $index • ${episode.artist}",
                    color = HarmonixColors.Subtle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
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
