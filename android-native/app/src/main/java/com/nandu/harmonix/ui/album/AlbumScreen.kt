package com.nandu.harmonix.ui.album

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Full movie-album screen. Direct port of `album_screen.dart`.
 *
 * Header: frosted blown-up artwork behind a sharp 110dp cover, a "MOVIE ALBUM" accent
 * badge, title, music director, and a year • language • song-count meta line. Actions:
 * "Play All" pill, shuffle, and add-whole-album-to-playlist (opens a sheet with a "New"
 * playlist option). The tracklist uses [TrackTile] with a **0-based** index — the Flutter
 * album screen passed `index + 1`, which double-incremented the displayed number and
 * desynced the playing position from the queue; that off-by-one is corrected here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlbumViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    library: LibraryViewModel = hiltViewModel(),
    follow: com.nandu.harmonix.ui.library.FollowViewModel = hiltViewModel(),
) {
    val album by viewModel.album.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val stub = viewModel.stub
    val tracks = album.tracks
    var showAddSheet by remember { mutableStateOf(false) }
    val savedAlbums by follow.albums.collectAsStateWithLifecycle()
    val isSaved = savedAlbums.any { it.id == stub.id }

    Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp),
        ) {
            // Header.
            item { AlbumHeader(stub = stub, songCount = if (tracks.isNotEmpty()) tracks.size else stub.songCount) }

            // Spotify Album Action Row: Save/Add on left, Shuffle & 56dp Green Play on right
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Save / Bookmark
                        PressableScale(
                            onTap = { follow.toggleSaveAlbum(if (tracks.isNotEmpty()) album else stub) },
                            pressedScale = 0.85f,
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (isSaved) "Saved" else "Save",
                                tint = if (isSaved) HarmonixColors.Accent else HarmonixColors.Gray70,
                                modifier = Modifier.size(28.dp),
                            )
                        }

                        // Add whole album to custom playlist
                        PressableScale(
                            onTap = { if (tracks.isNotEmpty()) showAddSheet = true },
                            pressedScale = 0.85f,
                            enabled = tracks.isNotEmpty(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = "Add to playlist",
                                tint = if (tracks.isNotEmpty()) HarmonixColors.Gray70 else HarmonixColors.Gray50,
                                modifier = Modifier.size(28.dp),
                            )
                        }

                        // Share Album
                        val context = androidx.compose.ui.platform.LocalContext.current
                        PressableScale(
                            onTap = {
                                com.nandu.harmonix.util.Share.album(context, stub)
                            },
                            pressedScale = 0.85f,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share Album",
                                tint = HarmonixColors.Gray70,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Shuffle button
                        PressableScale(
                            onTap = { if (tracks.isNotEmpty()) player.playQueue(tracks.shuffled(), 0) },
                            pressedScale = 0.85f,
                            enabled = tracks.isNotEmpty(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle play",
                                tint = HarmonixColors.Accent,
                                modifier = Modifier.size(26.dp),
                            )
                        }

                        // Large 56dp Circular Accent Play Button
                        PressableScale(
                            onTap = { if (tracks.isNotEmpty()) player.playQueue(tracks, 0) },
                            pressedScale = 0.92f,
                            enabled = tracks.isNotEmpty(),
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
                                    contentDescription = "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Tracks / states.
            if (loading && tracks.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HarmonixColors.Accent)
                    }
                }
            } else if (tracks.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No tracks available for this movie album.", color = HarmonixColors.Subtle)
                    }
                }
            } else {
                items(tracks.size, key = { "${tracks[it].source}:${tracks[it].id}:$it" }) { i ->
                    TrackTile(track = tracks[i], queue = tracks, index = i, showIndex = true, modifier = Modifier.animateItem())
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

    if (showAddSheet) {
        AddAlbumToPlaylistSheet(
            album = album,
            tracks = tracks,
            library = library,
            onDismiss = { showAddSheet = false },
        )
    }
}

@Composable
private fun AlbumHeader(stub: MovieAlbum, songCount: Int) {
    Box(modifier = Modifier.fillMaxWidth().height(330.dp)) {
        if (stub.imageUrl != null) {
            CoverImage(
                url = stub.imageUrl,
                modifier = Modifier.fillMaxSize().blur(40.dp),
                radius = 0.dp,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.3f),
                        0.7f to HarmonixColors.Background.copy(alpha = 0.8f),
                        1f to HarmonixColors.Background,
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            CoverImage(url = stub.imageUrl, modifier = Modifier.size(110.dp), radius = 10.dp)
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppRadius.xs))
                        .background(HarmonixColors.Accent.copy(alpha = 0.2f))
                        .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.5f), RoundedCornerShape(AppRadius.xs))
                        .padding(horizontal = AppSpacing.xs, vertical = 3.dp),
                ) {
                    Text(
                        "MOVIE ALBUM",
                        color = HarmonixColors.Accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stub.title,
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
                val director = stub.musicDirector
                if (!director.isNullOrEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        director,
                        color = HarmonixColors.Subtle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(4.dp))
                val meta = buildList {
                    stub.year?.takeIf { it.isNotEmpty() }?.let { add(it) }
                    stub.language?.takeIf { it.isNotEmpty() }?.let { add(it.uppercase()) }
                    add("$songCount Songs")
                }.joinToString("  •  ")
                Text(
                    meta,
                    color = HarmonixColors.Faint,
                    fontWeight = FontWeight.SemiBold,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun GlassCircleButton(icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onTap: () -> Unit) {
    PressableScale(onTap = { if (enabled) onTap() }, pressedScale = 0.86f, enabled = enabled) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(HarmonixColors.SurfaceHi.copy(alpha = if (enabled) 1f else 0.4f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                null,
                tint = HarmonixColors.White.copy(alpha = if (enabled) 1f else 0.4f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * "Add Album to Playlist" sheet — adds ALL [tracks] to a chosen playlist, or creates a
 * new one seeded with them. Ports `_showAddAllToPlaylistSheet` + `_showCreatePlaylistDialog`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAlbumToPlaylistSheet(
    album: MovieAlbum,
    tracks: List<Track>,
    library: LibraryViewModel,
    onDismiss: () -> Unit,
) {
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf(album.title) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = HarmonixColors.SurfaceAlt,
    ) {
        Column(Modifier.padding(bottom = AppSpacing.md)) {
            if (creating) {
                Text(
                    "New Playlist Name",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                        .clip(RoundedCornerShape(AppRadius.sm))
                        .background(HarmonixColors.Surface)
                        .padding(horizontal = AppSpacing.sm, vertical = 14.dp),
                ) {
                    if (newName.isEmpty()) {
                        Text("Playlist Name", color = HarmonixColors.Subtle)
                    }
                    BasicTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        cursorBrush = SolidColor(HarmonixColors.Accent),
                        textStyle = androidx.compose.material3.MaterialTheme.typography.bodyLarge.copy(color = HarmonixColors.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Cancel",
                        color = HarmonixColors.Subtle,
                        modifier = Modifier.clickable { onDismiss() }.padding(AppSpacing.sm),
                    )
                    Spacer(Modifier.width(AppSpacing.sm))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(HarmonixColors.Accent)
                            .clickable {
                                val name = newName.trim()
                                if (name.isNotEmpty()) {
                                    library.createPlaylistWithTracks(name, tracks)
                                    onDismiss()
                                    snackbar("Created playlist \"$name\" with ${tracks.size} tracks")
                                }
                            }
                            .padding(horizontal = AppSpacing.md, vertical = 10.dp),
                    ) {
                        Text("Create", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Add Album to Playlist",
                        color = HarmonixColors.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    )
                    Row(
                        modifier = Modifier.clickable { creating = true }.padding(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = HarmonixColors.Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", color = HarmonixColors.Accent)
                    }
                }
                if (playlists.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("No custom playlists created yet.", color = HarmonixColors.Subtle)
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.full))
                                .background(HarmonixColors.Accent)
                                .clickable { creating = true }
                                .padding(horizontal = AppSpacing.md, vertical = 10.dp),
                        ) {
                            Text("Create Playlist with Album", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        playlists.forEach { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        tracks.forEach { library.addTrackToPlaylist(p.id, it) }
                                        onDismiss()
                                        snackbar("Added ${tracks.size} tracks from \"${album.title}\" to ${p.name}")
                                    }
                                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(AppRadius.xs))
                                        .background(HarmonixColors.Surface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = HarmonixColors.Accent)
                                }
                                Spacer(Modifier.width(AppSpacing.sm))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${p.tracks.size} tracks", color = HarmonixColors.Subtle, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
