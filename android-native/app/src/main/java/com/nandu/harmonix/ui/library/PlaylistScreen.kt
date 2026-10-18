package com.nandu.harmonix.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.downloads.DownloadViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Custom / imported playlist detail. This is the screen that was missing — imports create
 * a [com.nandu.harmonix.data.model.CustomPlaylist] via `createPlaylistWithTracks`, but there
 * was no route to open one, so imported songs appeared nowhere. Reads the playlist
 * reactively from [LibraryViewModel.playlists] by id (millis-string, URL-safe path arg).
 *
 * Uses the same art-forward, monochrome-chrome header as [com.nandu.harmonix.ui.collection.CollectionScreen]
 * (first track's blurred artwork scrimmed to black), and the shared [TrackTile] with an
 * `onRemove` that removes the track from *this* playlist. Play/Shuffle/Download-all +
 * delete-playlist actions match the premium-app baseline.
 */
@Composable
fun PlaylistScreen(
    playlistId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    library: LibraryViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    downloadVm: DownloadViewModel = hiltViewModel(),
) {
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val liked by library.liked.collectAsStateWithLifecycle()
    val playerState by player.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    var showEdit by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }

    val isLikedPlaylist = playlistId == "liked_songs"
    val playlist = if (isLikedPlaylist) {
        CustomPlaylist(
            id = "liked_songs",
            name = "Liked Songs",
            description = "Your favorite tracks, saved in one place",
            tracks = liked,
            coverUrl = liked.firstOrNull()?.imageUrl,
        )
    } else {
        playlists.firstOrNull { it.id == playlistId }
    }

    // Playlist was deleted out from under us (e.g. delete then back-stack redraw) — bounce.
    if (playlist == null) {
        Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
            IconButton(onClick = onBack, modifier = Modifier.padding(top = AppSpacing.xs, start = AppSpacing.xs)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, "Back", tint = HarmonixColors.White, modifier = Modifier.size(20.dp))
            }
            Text(
                "Playlist not found",
                color = HarmonixColors.Faint,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        return
    }

    val tracks = playlist.tracks
    val headerArt = playlist.coverUrl ?: tracks.firstOrNull()?.imageUrl
    val isCurrentQueue = tracks.isNotEmpty() &&
        playerState.queue.firstOrNull()?.id == tracks.first().id

    Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
        if (reordering) {
            ReorderablePlaylist(
                name = playlist.name,
                tracks = tracks,
                onMove = { from, to -> library.reorderPlaylistTracks(playlist.id, from, to) },
                onDone = { reordering = false },
            )
        } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp),
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                    if (isLikedPlaylist) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF450AF5),
                                            Color(0xFF220A6B),
                                            HarmonixColors.Background,
                                        )
                                    )
                                ),
                        )
                    } else if (headerArt != null) {
                        CoverImage(url = headerArt, modifier = Modifier.fillMaxSize().blur(40.dp), radius = 0.dp)
                    }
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
                            "PLAYLIST",
                            color = HarmonixColors.Accent,
                            fontWeight = FontWeight.Black,
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            playlist.name,
                            color = HarmonixColors.White,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                        )
                        if (playlist.description.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                playlist.description,
                                color = HarmonixColors.Subtle,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(
                            "${tracks.size} ${if (tracks.size == 1) "song" else "songs"}",
                            color = HarmonixColors.Faint,
                            fontWeight = FontWeight.SemiBold,
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            if (tracks.isNotEmpty()) {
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
                                player.playQueue(tracks, 0)
                                player.toggleShuffle()
                            }) {
                                Icon(Icons.Rounded.Shuffle, "Shuffle Play", tint = HarmonixColors.Subtle, modifier = Modifier.size(26.dp))
                            }
                            IconButton(onClick = {
                                downloadVm.downloadPlaylist(tracks)
                                snackbar("Downloading ${tracks.size} songs from \"${playlist.name}\"")
                            }) {
                                Icon(Icons.Rounded.Download, "Download all", tint = HarmonixColors.Subtle, modifier = Modifier.size(26.dp))
                            }
                            val context = androidx.compose.ui.platform.LocalContext.current
                            IconButton(onClick = {
                                com.nandu.harmonix.util.Share.playlist(context, playlist.id, playlist.name)
                            }) {
                                Icon(Icons.Rounded.Share, "Share playlist", tint = HarmonixColors.Subtle, modifier = Modifier.size(24.dp))
                            }
                            if (!isLikedPlaylist) {
                                IconButton(onClick = { showEdit = true }) {
                                    Icon(Icons.Rounded.Edit, "Edit playlist", tint = HarmonixColors.Subtle, modifier = Modifier.size(24.dp))
                                }
                                if (tracks.size > 1) {
                                    IconButton(onClick = { reordering = true }) {
                                        Icon(Icons.Rounded.SwapVert, "Reorder songs", tint = HarmonixColors.Subtle, modifier = Modifier.size(26.dp))
                                    }
                                }
                                IconButton(onClick = {
                                    library.deletePlaylist(playlist.id)
                                    snackbar("Deleted playlist \"${playlist.name}\"")
                                    onBack()
                                }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete playlist", tint = HarmonixColors.Subtle, modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                        PressableScale(
                            onTap = {
                                if (isCurrentQueue) player.togglePlay()
                                else player.playQueue(tracks, 0)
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
                                    tint = Color.Black,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }
                }

                items(tracks.size, key = { "${tracks[it].source}:${tracks[it].id}:$it" }) { i ->
                    val track = tracks[i]
                    TrackTile(
                        track = track,
                        queue = tracks,
                        index = i,
                        showIndex = true,
                        modifier = Modifier.animateItem(),
                        onRemove = {
                            if (isLikedPlaylist) {
                                library.toggleLike(track)
                                snackbar("Removed from Liked Songs")
                            } else {
                                library.removeTrackFromPlaylist(playlist.id, track.id)
                                snackbar("Removed \"${track.title}\"")
                            }
                        },
                    )
                }
            } else {
                item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (isLikedPlaylist) "No liked songs yet. Tap the heart on any song to save it here."
                            else "This playlist is empty",
                            color = HarmonixColors.Faint,
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onBack,
            modifier = Modifier.padding(top = AppSpacing.xs, start = AppSpacing.xs),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, "Back", tint = HarmonixColors.White, modifier = Modifier.size(20.dp))
        }
        }
    }

    if (showEdit) {
        EditPlaylistDialog(
            initialName = playlist.name,
            initialDescription = playlist.description,
            selectedCover = playlist.coverUrl,
            coverChoices = tracks.mapNotNull { it.imageUrl }.distinct().take(12),
            onDismiss = { showEdit = false },
            onSave = { name, desc, cover ->
                library.updatePlaylistMeta(playlist.id, name, desc)
                library.setPlaylistCover(playlist.id, cover)
                showEdit = false
                snackbar("Playlist updated")
            },
        )
    }
}

/**
 * Playlist "reorder mode": a compact, distraction-free list with long-press drag-to-reorder
 * (same self-contained gesture technique as [com.nandu.harmonix.ui.queue.QueueScreen], no extra
 * dependency) PLUS explicit Move-up / Move-down buttons per row so reordering never depends on
 * dragging alone (WCAG 2.2 AA single-pointer/keyboard alternative). Each move commits one step
 * via [onMove]; the settled order re-renders from observed state. "Done" exits back to browse.
 */
@Composable
private fun ReorderablePlaylist(
    name: String,
    tracks: List<Track>,
    onMove: (Int, Int) -> Unit,
    onDone: () -> Unit,
) {
    val listState = rememberLazyListState()
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { 64.dp.toPx() }

    Column(Modifier.fillMaxSize()) {
        // Header: title + Done.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, color = HarmonixColors.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                Text("Drag the handle, or use the arrows", color = HarmonixColors.Faint, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
            PressableScale(onTap = onDone, haptic = false) {
                Box(Modifier.padding(horizontal = AppSpacing.sm, vertical = 6.dp)) {
                    Text("Done", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tracks.size) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            val info = listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { offset.y.toInt() in it.offset..(it.offset + it.size) }
                            val idx = info?.index ?: return@detectDragGesturesAfterLongPress
                            draggingIndex = idx
                            dragOffsetY = 0f
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            val from = draggingIndex ?: return@detectDragGesturesAfterLongPress
                            dragOffsetY += drag.y
                            if (dragOffsetY > rowHeightPx && from < tracks.lastIndex) {
                                onMove(from, from + 1)
                                draggingIndex = from + 1
                                dragOffsetY -= rowHeightPx
                            } else if (dragOffsetY < -rowHeightPx && from > 0) {
                                onMove(from, from - 1)
                                draggingIndex = from - 1
                                dragOffsetY += rowHeightPx
                            }
                        },
                        onDragEnd = { draggingIndex = null; dragOffsetY = 0f },
                        onDragCancel = { draggingIndex = null; dragOffsetY = 0f },
                    )
                },
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            items(tracks.size, key = { "${tracks[it].source}:${tracks[it].id}:$it" }) { i ->
                val track = tracks[i]
                val isDragging = draggingIndex == i
                ReorderRow(
                    track = track,
                    dragging = isDragging,
                    canMoveUp = i > 0,
                    canMoveDown = i < tracks.lastIndex,
                    onMoveUp = { onMove(i, i - 1) },
                    onMoveDown = { onMove(i, i + 1) },
                    modifier = if (isDragging) Modifier.graphicsLayer { translationY = dragOffsetY } else Modifier,
                )
            }
        }
    }
}

@Composable
private fun ReorderRow(
    track: Track,
    dragging: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(if (dragging) HarmonixColors.SurfaceHi else Color.Transparent)
            .padding(horizontal = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(url = track.imageUrl, modifier = Modifier.size(46.dp), radius = 8.dp)
        Spacer(Modifier.width(AppSpacing.sm))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.size(2.dp))
            Text(track.artist, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        // Explicit up/down (single-pointer alternative to dragging).
        IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.KeyboardArrowUp, "Move up", tint = if (canMoveUp) HarmonixColors.Subtle else HarmonixColors.Faint.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.KeyboardArrowDown, "Move down", tint = if (canMoveDown) HarmonixColors.Subtle else HarmonixColors.Faint.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.DragHandle, "Drag to reorder", tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
    }
}

/** Edit a playlist's name, description, and cover (chosen from its track artworks). */
@Composable
private fun EditPlaylistDialog(
    initialName: String,
    initialDescription: String,
    selectedCover: String?,
    coverChoices: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, cover: String?) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var cover by remember { mutableStateOf(selectedCover) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
        titleContentColor = HarmonixColors.White,
        title = { Text("Edit playlist", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name", color = HarmonixColors.Subtle) },
                    colors = editFieldColors(),
                )
                Spacer(Modifier.height(AppSpacing.sm))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description", color = HarmonixColors.Subtle) },
                    colors = editFieldColors(),
                )
                if (coverChoices.isNotEmpty()) {
                    Spacer(Modifier.height(AppSpacing.sm))
                    Text("Cover", color = HarmonixColors.Subtle, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        items(coverChoices, key = { it }) { art ->
                            val selected = art == cover
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                    .then(if (selected) Modifier.border(2.dp, HarmonixColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)) else Modifier)
                                    .clickable { cover = if (selected) null else art },
                            ) {
                                CoverImage(url = art, modifier = Modifier.fillMaxSize(), radius = 8.dp)
                                if (selected) {
                                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, description, cover) }) {
                Text("Save", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = HarmonixColors.White) } },
    )
}

@Composable
private fun editFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = HarmonixColors.White,
    unfocusedTextColor = HarmonixColors.White,
    cursorColor = HarmonixColors.Accent,
    focusedBorderColor = HarmonixColors.Accent,
    unfocusedBorderColor = HarmonixColors.Border,
)
