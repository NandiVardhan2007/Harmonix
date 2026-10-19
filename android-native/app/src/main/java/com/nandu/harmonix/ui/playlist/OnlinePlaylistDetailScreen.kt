package com.nandu.harmonix.ui.playlist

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

import androidx.compose.material.icons.rounded.Download
import com.nandu.harmonix.ui.downloads.DownloadViewModel
import com.nandu.harmonix.ui.library.LibraryViewModel

/**
 * Dedicated Online Playlist Detail Screen.
 * Spotify-standard collapsible header, fluid artwork tint gradient backdrop,
 * curator metadata, sticky play/shuffle action row, and in-playlist filter.
 */
@Composable
fun OnlinePlaylistDetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnlinePlaylistViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    library: LibraryViewModel = hiltViewModel(),
    downloadVm: DownloadViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedPlaylists by library.playlists.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    val snackbar = LocalSnackbar.current

    val isSaved = savedPlaylists.any {
        it.id == viewModel.playlistId ||
            (uiState is PlaylistDetailUiState.Success && it.id == (uiState as PlaylistDetailUiState.Success).details.id)
    }

    Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
        when (val state = uiState) {
            is PlaylistDetailUiState.Loading -> {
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
                            Text("Loading playlist...", color = HarmonixColors.Subtle, fontSize = 14.sp)
                        }
                    }
                }
            }

            is PlaylistDetailUiState.Error -> {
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

            is PlaylistDetailUiState.Success -> {
                val d = state.details
                val allTracks = d.tracks
                val filteredTracks = remember(allTracks, searchQuery) {
                    if (searchQuery.isBlank()) allTracks
                    else allTracks.filter {
                        it.title.contains(searchQuery, ignoreCase = true) ||
                            it.artist.contains(searchQuery, ignoreCase = true)
                    }
                }

                // Ambient blurred artwork tint
                val artTint = com.nandu.harmonix.ui.components.rememberArtworkTint(d.imageUrl)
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
                            Spacer(Modifier.weight(1f))
                            val context = androidx.compose.ui.platform.LocalContext.current
                            PressableScale(
                                onTap = {
                                    com.nandu.harmonix.util.Share.playlist(context, d.id, d.title)
                                },
                                haptic = false,
                            ) {
                                Box(Modifier.padding(8.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share Playlist",
                                        tint = HarmonixColors.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Playlist Header Hero
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CoverImage(
                                url = d.imageUrl,
                                modifier = Modifier.size(170.dp),
                                radius = 8.dp,
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = d.title,
                                color = HarmonixColors.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                            val editorialSubtitle = d.subtitle?.takeIf {
                                !it.contains("song", ignoreCase = true) && !it.contains("follower", ignoreCase = true)
                            }
                            if (!editorialSubtitle.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = editorialSubtitle,
                                    color = HarmonixColors.Gray70,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${allTracks.size} songs" + if (!d.fanCount.isNullOrBlank()) " • ${d.fanCount} saves" else "",
                                color = HarmonixColors.Gray70,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    // Action Row: Like | Filter | Shuffle | Play (56dp Green)
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.md, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                PressableScale(onTap = {
                                    val newSaved = library.toggleSaveOnlinePlaylist(
                                        id = d.id,
                                        name = d.title,
                                        tracks = allTracks.take(30),
                                        coverUrl = d.imageUrl,
                                        description = d.subtitle ?: "Online Playlist",
                                    )
                                    snackbar(if (newSaved) "Saved to your library" else "Removed from your library")
                                }) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (isSaved) "Remove from library" else "Save to library",
                                        tint = if (isSaved) HarmonixColors.Accent else HarmonixColors.Gray70,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }

                                PressableScale(onTap = {
                                    if (allTracks.isNotEmpty()) {
                                        downloadVm.downloadPlaylist(allTracks)
                                        snackbar("Downloading ${allTracks.size} songs from \"${d.title}\"")
                                    }
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Download all",
                                        tint = HarmonixColors.Gray70,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }

                                PressableScale(onTap = {
                                    if (allTracks.isNotEmpty()) {
                                        player.playQueue(allTracks.shuffled(), 0)
                                    }
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = HarmonixColors.Gray70,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                            }

                            // Accent 56dp Circular Play Button
                            PressableScale(
                                onTap = {
                                    if (allTracks.isNotEmpty()) player.playQueue(allTracks, 0)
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
                                        contentDescription = "Play all",
                                        tint = Color.Black,
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                            }
                        }
                    }

                    // In-Playlist Filter Bar
                    if (allTracks.size > 8) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.md, vertical = 4.dp)
                                    .clip(RoundedCornerShape(AppRadius.sm))
                                    .background(HarmonixColors.Gray15)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = HarmonixColors.Gray70, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(HarmonixColors.Accent),
                                    textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium.copy(color = HarmonixColors.White),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { innerTextField ->
                                        if (searchQuery.isEmpty()) {
                                            Text("Find in playlist", color = HarmonixColors.Gray70, fontSize = 13.sp)
                                        }
                                        innerTextField()
                                    },
                                )
                            }
                        }
                    }

                    // Tracklist Items
                    itemsIndexed(filteredTracks, key = { i, it -> "${it.source}:${it.id}:$i" }) { index, track ->
                        TrackTile(
                            track = track,
                            queue = filteredTracks,
                            index = index,
                            showIndex = true,
                        )
                    }
                }
            }
        }
    }
}
