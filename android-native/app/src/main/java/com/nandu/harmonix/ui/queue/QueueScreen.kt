package com.nandu.harmonix.ui.queue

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.downloads.DownloadViewModel
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Playing-queue screen. Surfaces the live [com.nandu.harmonix.playback.PlayerUiState.queue]:
 * the current track pinned at the top, the up-next list below with long-press drag-to-reorder
 * ([PlayerViewModel.reorderQueue]), tap-to-jump ([PlayerViewModel.jumpToQueueIndex]) and
 * remove ([PlayerViewModel.removeFromQueue]). "Save as playlist" reuses
 * [LibraryViewModel.createPlaylistWithTracks]; "Clear" stops playback ([PlayerViewModel.stop]).
 *
 * Reorder is a self-contained long-press drag over the LazyColumn (no extra dependency): we
 * track the dragged row + accumulated offset, commit a move as the pointer crosses a row
 * boundary, and let the observed state re-render the settled order.
 */
@Composable
fun QueueScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    player: PlayerViewModel = hiltViewModel(),
    library: LibraryViewModel = hiltViewModel(),
    downloadVm: DownloadViewModel = hiltViewModel(),
) {
    val state by player.state.collectAsStateWithLifecycle()
    val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
    val activeIds by downloadVm.activeIds.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val queue = state.queue
    val current = state.current
    val currentIndex = state.index

    var showSave by remember { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }

    // Up-next = everything after the current index.
    val upNextStart = if (currentIndex >= 0) currentIndex + 1 else 0

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Top bar.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PressableScale(onTap = onBack, haptic = false) {
                    Box(Modifier.padding(8.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Close", tint = HarmonixColors.White, modifier = Modifier.size(28.dp))
                    }
                }
                Text(
                    "Queue",
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
                if (queue.isNotEmpty()) {
                    PressableScale(onTap = { showSave = true }, haptic = false) {
                        Box(Modifier.padding(8.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save queue as playlist", tint = HarmonixColors.White, modifier = Modifier.size(24.dp))
                        }
                    }
                    PressableScale(onTap = { showClear = true }, haptic = false) {
                        Box(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                            Text("Clear", color = HarmonixColors.AccentBright, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (queue.isEmpty() || current == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Your queue is empty", color = HarmonixColors.Subtle)
                }
                return@Column
            }

            QueueList(
                queue = queue,
                currentIndex = currentIndex,
                upNextStart = upNextStart,
                downloads = downloads,
                activeIds = activeIds,
                smartInjectedTrackIds = state.smartInjectedTrackIds,
                onJump = { player.jumpToQueueIndex(it) },
                onRemove = { player.removeFromQueue(it) },
                onMove = { from, to -> player.reorderQueue(from, to) },
                onDownload = { track ->
                    if (downloads.containsKey(track.id)) {
                        downloadVm.delete(track.id)
                        snackbar("Removed download: \"${track.title}\"")
                    } else if (activeIds.contains(track.id)) {
                        downloadVm.cancel(track.id)
                        snackbar("Cancelled download: \"${track.title}\"")
                    } else {
                        downloadVm.download(track)
                        snackbar("Downloading \"${track.title}\"")
                    }
                },
            )
        }
    }

    if (showSave) {
        SaveQueueDialog(
            onDismiss = { showSave = false },
            onConfirm = { name ->
                library.createPlaylistWithTracks(name, queue)
                showSave = false
                snackbar("Saved \"$name\" · ${queue.size} songs")
            },
        )
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            containerColor = HarmonixColors.SurfaceAlt,
            titleContentColor = HarmonixColors.White,
            textContentColor = HarmonixColors.Subtle,
            title = { Text("Clear queue?", fontWeight = FontWeight.Bold) },
            text = { Text("This stops playback and empties the current queue. Your library isn't affected.") },
            confirmButton = {
                TextButton(onClick = {
                    player.stop()
                    showClear = false
                    onBack()
                }) { Text("Clear", color = HarmonixColors.AccentBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClear = false }) { Text("Cancel", color = HarmonixColors.White) }
            },
        )
    }
}

@Composable
private fun QueueList(
    queue: List<Track>,
    currentIndex: Int,
    upNextStart: Int,
    downloads: Map<String, com.nandu.harmonix.data.model.DownloadedTrack>,
    activeIds: Set<String>,
    smartInjectedTrackIds: Set<String> = emptySet(),
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDownload: (Track) -> Unit,
) {
    val listState = rememberLazyListState()
    // Drag state: the queue index being dragged and the accumulated vertical drag in px.
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    val rowHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
    // The long-lived pointerInput block below captures these once; playback advancing
    // changes currentIndex/upNextStart (and the queue) without a size change, so read them
    // through rememberUpdatedState to avoid acting on stale bounds and reordering wrong rows.
    val currentQueue by rememberUpdatedState(queue)
    val currentUpNextStart by rememberUpdatedState(upNextStart)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        val info = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { offset.y.toInt() in it.offset..(it.offset + it.size) }
                        // itemIndex 0 is the "Now playing" header; queue rows start at index 1.
                        val itemIndex = info?.index ?: return@detectDragGesturesAfterLongPress
                        val q = headerAwareQueueIndex(itemIndex, currentUpNextStart) ?: return@detectDragGesturesAfterLongPress
                        draggingIndex = q
                        dragOffsetY = 0f
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        val from = draggingIndex ?: return@detectDragGesturesAfterLongPress
                        dragOffsetY += drag.y
                        // Commit a one-step move each time the accumulated offset crosses a row.
                        if (dragOffsetY > rowHeightPx && from < currentQueue.lastIndex) {
                            onMove(from, from + 1)
                            draggingIndex = from + 1
                            dragOffsetY -= rowHeightPx
                        } else if (dragOffsetY < -rowHeightPx && from > currentUpNextStart) {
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
        // Now playing header.
        item(key = "np-header") {
            val np = queue.getOrNull(currentIndex)
            if (np != null) {
                Column {
                    SectionLabel("Now playing")
                    QueueRow(
                        track = np,
                        isCurrent = true,
                        dragging = false,
                        isDownloaded = downloads.containsKey(np.id),
                        isDownloading = activeIds.contains(np.id),
                        isSmartPick = smartInjectedTrackIds.contains(np.id),
                        onTap = {},
                        onRemove = null,
                        onDownload = { onDownload(np) },
                    )
                    Spacer(Modifier.height(AppSpacing.xs))
                    SectionLabel("Up next · ${(queue.size - upNextStart).coerceAtLeast(0)}")
                }
            }
        }

        // Up-next rows.
        val upNext = if (upNextStart <= queue.lastIndex) queue.subList(upNextStart, queue.size) else emptyList()
        items(upNext.size, key = { "q:${upNextStart + it}:${upNext[it].source}:${upNext[it].id}" }) { i ->
            val qIndex = upNextStart + i
            val track = upNext[i]
            val isDragging = draggingIndex == qIndex
            QueueRow(
                track = track,
                isCurrent = false,
                dragging = isDragging,
                isDownloaded = downloads.containsKey(track.id),
                isDownloading = activeIds.contains(track.id),
                isSmartPick = smartInjectedTrackIds.contains(track.id),
                modifier = if (isDragging) Modifier.graphicsLayer { translationY = dragOffsetY } else Modifier,
                onTap = { onJump(qIndex) },
                onRemove = { onRemove(qIndex) },
                onDownload = { onDownload(track) },
            )
        }
    }
}

/** Maps a LazyColumn item index (0 = header block) to a queue index in the up-next range. */
private fun headerAwareQueueIndex(itemIndex: Int, upNextStart: Int): Int? {
    // item 0 is the header block; up-next rows are items 1..n → queue upNextStart..
    if (itemIndex < 1) return null
    return upNextStart + (itemIndex - 1)
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.sm, bottom = AppSpacing.xs),
        color = HarmonixColors.Subtle,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 1.sp,
    )
}

@Composable
private fun QueueRow(
    track: Track,
    isCurrent: Boolean,
    dragging: Boolean,
    isDownloaded: Boolean = false,
    isDownloading: Boolean = false,
    isSmartPick: Boolean = false,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onRemove: (() -> Unit)?,
    onDownload: (() -> Unit)? = null,
) {
    val bg = if (dragging) HarmonixColors.SurfaceHi else Color.Transparent
    PressableScale(onTap = onTap, pressedScale = 0.99f, haptic = false, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(bg)
                .padding(horizontal = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CoverImage(url = track.imageUrl, modifier = Modifier.size(46.dp), radius = AppRadius.xs)
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(AppRadius.xs))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = HarmonixColors.Accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.width(AppSpacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    color = if (isCurrent) HarmonixColors.Accent else HarmonixColors.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.size(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSmartPick) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = "Smart Pick",
                            tint = HarmonixColors.Accent,
                            modifier = Modifier.size(11.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "Smart Pick • ",
                            color = HarmonixColors.Accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }
                    if (isDownloading) {
                        Icon(
                            Icons.Rounded.Downloading,
                            contentDescription = "Downloading",
                            tint = HarmonixColors.AccentBright,
                            modifier = Modifier.size(13.dp),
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
                        track.artist,
                        color = HarmonixColors.Subtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (onDownload != null) {
                PressableScale(onTap = onDownload, pressedScale = 0.85f, haptic = false) {
                    Box(Modifier.padding(6.dp)) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = HarmonixColors.Accent,
                            )
                        } else if (isDownloaded) {
                            Icon(Icons.Rounded.DownloadDone, "Downloaded", tint = HarmonixColors.Accent, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Rounded.Download, "Download", tint = HarmonixColors.Faint, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            if (onRemove != null) {
                PressableScale(onTap = onRemove, pressedScale = 0.85f, haptic = false) {
                    Box(Modifier.padding(6.dp)) {
                        Icon(Icons.Rounded.Close, "Remove from queue", tint = HarmonixColors.Faint, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.DragHandle, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun SaveQueueDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue("")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
        titleContentColor = HarmonixColors.White,
        textContentColor = HarmonixColors.Subtle,
        title = { Text("Save queue as playlist", fontWeight = FontWeight.Bold) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Playlist name", color = HarmonixColors.Faint) },
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = HarmonixColors.White,
                    unfocusedTextColor = HarmonixColors.White,
                    cursorColor = HarmonixColors.Accent,
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.Border,
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { val n = text.text.trim(); if (n.isNotEmpty()) onConfirm(n) },
            ) { Text("Save", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = HarmonixColors.White) }
        },
    )
}
