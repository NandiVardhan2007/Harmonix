package com.nandu.harmonix.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import com.nandu.harmonix.ui.ai.AiPlaylistSheet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import com.nandu.harmonix.data.source.FollowedPodcastShow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.nandu.harmonix.ui.theme.LiquidGlassPreset
import com.nandu.harmonix.ui.theme.LocalLiquidGlass
import com.nandu.harmonix.ui.theme.liquidGlassChrome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.data.model.PlaylistFolder
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.topFadingEdge
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.downloads.DownloadViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

private enum class LibraryTab(val label: String) {
    Playlists("Playlists"), Artists("Artists"), Albums("Albums"), Podcasts("Podcasts"), Downloads("Downloads"), History("History")
}

private enum class SortMode { Recent, Alpha }

/**
 * Library. Reworked into filter tabs — Playlists, Songs (liked), Artists, Albums,
 * Podcasts, Downloads, History — each backed by data that already exists.
 * Adds a sort toggle (Recent / A–Z) on Playlists + Songs and a Create-playlist action.
 * Empty states are per-tab.
 */
@Composable
fun LibraryScreen(
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (com.nandu.harmonix.data.model.MovieAlbum) -> Unit = {},
    onOpenPodcastShow: (String, String) -> Unit = { _, _ -> },
    onOpenStats: () -> Unit = {},
    onOpenFmRadio: () -> Unit = {},
    modifier: Modifier = Modifier,
    library: LibraryViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    downloadVm: DownloadViewModel = hiltViewModel(),
    follow: FollowViewModel = hiltViewModel(),
) {
    val liked by library.liked.collectAsStateWithLifecycle()
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val folders by library.folders.collectAsStateWithLifecycle()
    val history by library.recentlyPlayed.collectAsStateWithLifecycle()
    val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
    val followedArtists by follow.artists.collectAsStateWithLifecycle()
    val savedAlbums by follow.albums.collectAsStateWithLifecycle()
    val followedPodcasts by follow.podcasts.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(LibraryTab.Playlists) }
    var sort by rememberSaveable { mutableStateOf(SortMode.Recent) }
    var showCreate by remember { mutableStateOf(false) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var showAiPlaylist by remember { mutableStateOf(false) }
    var moveTarget by remember { mutableStateOf<CustomPlaylist?>(null) }
    var renameTarget by remember { mutableStateOf<PlaylistFolder?>(null) }
    var deleteTarget by remember { mutableStateOf<PlaylistFolder?>(null) }
    val snackbar = LocalSnackbar.current

    LaunchedEffect(Unit) {
        library.syncNow()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background),
    ) {
        // Header + Create.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.md, end = AppSpacing.xs, top = AppSpacing.md, bottom = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Your Library",
                modifier = Modifier.weight(1f),
                color = HarmonixColors.White,
                fontWeight = FontWeight.Black,
                style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                PressableScale(onTap = onOpenStats, pressedScale = 0.9f) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(HarmonixColors.SurfaceHi)
                            .padding(horizontal = AppSpacing.sm, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.BarChart, null, tint = HarmonixColors.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stats", color = HarmonixColors.White, fontWeight = FontWeight.Bold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.width(8.dp))
                PressableScale(onTap = { showAiPlaylist = true }, pressedScale = 0.9f) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(HarmonixColors.Accent.copy(alpha = 0.2f))
                            .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.4f), RoundedCornerShape(AppRadius.full))
                            .padding(horizontal = AppSpacing.sm, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = HarmonixColors.Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI Mix", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.width(8.dp))
                PressableScale(onTap = { showCreate = true }, pressedScale = 0.9f) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.full))
                            .background(HarmonixColors.SurfaceHi)
                            .padding(horizontal = AppSpacing.sm, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = HarmonixColors.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", color = HarmonixColors.White, fontWeight = FontWeight.Bold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Tabs.
        LazyRow(
            contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            items(LibraryTab.entries.size) { i ->
                val t = LibraryTab.entries[i]
                FilterChip(label = t.label, selected = tab == t) { tab = t }
            }
        }

        // Sort control (Playlists only).
        if (tab == LibraryTab.Playlists) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                PressableScale(onTap = { sort = if (sort == SortMode.Recent) SortMode.Alpha else SortMode.Recent }, pressedScale = 0.94f, haptic = false) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (sort == SortMode.Alpha) Icons.Rounded.SortByAlpha else Icons.Rounded.Schedule,
                            null, tint = HarmonixColors.Subtle, modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (sort == SortMode.Alpha) "A–Z" else "Recent",
                            color = HarmonixColors.Subtle,
                            fontWeight = FontWeight.SemiBold,
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        // Tab content glides in the direction of travel as you switch tabs.
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (slideInHorizontally(androidx.compose.animation.core.tween(260)) { w -> dir * w / 5 } +
                    fadeIn(androidx.compose.animation.core.tween(220))) togetherWith
                    fadeOut(androidx.compose.animation.core.tween(120))
            },
            label = "libraryTab",
        ) { t ->
            Box(Modifier.fillMaxSize()) {
                when (t) {
                    LibraryTab.Playlists -> PlaylistsTab(
                        playlists = playlists,
                        folders = folders,
                        likedCount = liked.size,
                        sort = sort,
                        onOpen = onOpenPlaylist,
                        onNewFolder = { showCreateFolder = true },
                        onMoveToFolder = { moveTarget = it },
                        onRenameFolder = { renameTarget = it },
                        onDeleteFolder = { deleteTarget = it },
                    )
                    LibraryTab.Artists -> ArtistsTab(followedArtists, onOpenArtist)
                    LibraryTab.Albums -> AlbumsTab(savedAlbums, onOpenAlbum)
                    LibraryTab.Podcasts -> PodcastsTab(followedPodcasts, onOpenPodcastShow)
                    LibraryTab.Downloads -> DownloadsTab(downloads.values.map { it.track }, downloadVm)
                    LibraryTab.History -> HistoryTab(history, player) { library.clearHistory() }
                }
            }
        }
    }

    if (showAiPlaylist) {
        AiPlaylistSheet(onDismiss = { showAiPlaylist = false })
    }

    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onConfirm = { name ->
                library.createPlaylist(name)
                showCreate = false
                snackbar("Created \"$name\"")
            },
        )
    }

    if (showCreateFolder) {
        TextInputDialog(
            title = "New folder",
            placeholder = "Folder name",
            confirmLabel = "Create",
            onDismiss = { showCreateFolder = false },
            onConfirm = { name ->
                library.createFolder(name)
                showCreateFolder = false
                snackbar("Folder \"$name\" created")
            },
        )
    }

    renameTarget?.let { folder ->
        TextInputDialog(
            title = "Rename folder",
            placeholder = "Folder name",
            confirmLabel = "Save",
            initial = folder.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                library.renameFolder(folder.id, name)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { folder ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = HarmonixColors.SurfaceAlt,
            titleContentColor = HarmonixColors.White,
            textContentColor = HarmonixColors.Subtle,
            title = { Text("Delete folder?", fontWeight = FontWeight.Bold) },
            text = { Text("\"${folder.name}\" will be removed. Its playlists move back to your library — they aren't deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    library.deleteFolder(folder.id)
                    deleteTarget = null
                    snackbar("Folder deleted")
                }) { Text("Delete", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = HarmonixColors.White) } },
        )
    }

    moveTarget?.let { playlist ->
        MoveToFolderDialog(
            playlist = playlist,
            folders = folders,
            onDismiss = { moveTarget = null },
            onSelect = { folderId ->
                library.movePlaylistToFolder(playlist.id, folderId)
                moveTarget = null
                snackbar(if (folderId == null) "Removed from folder" else "Moved to folder")
            },
        )
    }
}

@Composable
private fun PlaylistsTab(
    playlists: List<CustomPlaylist>,
    folders: List<PlaylistFolder>,
    likedCount: Int,
    sort: SortMode,
    onOpen: (String) -> Unit,
    onNewFolder: () -> Unit,
    onMoveToFolder: (CustomPlaylist) -> Unit,
    onRenameFolder: (PlaylistFolder) -> Unit,
    onDeleteFolder: (PlaylistFolder) -> Unit,
) {
    fun sortPlaylists(list: List<CustomPlaylist>) = when (sort) {
        SortMode.Alpha -> list.sortedBy { it.name.lowercase() }
        SortMode.Recent -> list.sortedByDescending { it.createdAt }
    }

    val folderIds = folders.map { it.id }.toSet()
    // A playlist sits at the root when it has no folder, or references a folder that
    // no longer exists (defensive — deleteFolder already reparents, but be safe).
    val root = sortPlaylists(playlists.filter { it.folderId == null || it.folderId !in folderIds })
    val sortedFolders = when (sort) {
        SortMode.Alpha -> folders.sortedBy { it.name.lowercase() }
        SortMode.Recent -> folders.sortedByDescending { it.createdAt }
    }

    LazyColumn(modifier = Modifier.topFadingEdge(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item(key = "new-folder") {
            NewFolderRow(onTap = onNewFolder, modifier = Modifier.animateItem())
        }
        item(key = "liked-songs-pinned") {
            LikedSongsPlaylistCard(
                songCount = likedCount,
                onOpen = { onOpen("liked_songs") },
                modifier = Modifier.animateItem(),
            )
        }
        sortedFolders.forEach { folder ->
            val inFolder = sortPlaylists(playlists.filter { it.folderId == folder.id })
            item(key = "folder:${folder.id}") {
                FolderHeader(
                    folder = folder,
                    count = inFolder.size,
                    onRename = { onRenameFolder(folder) },
                    onDelete = { onDeleteFolder(folder) },
                    modifier = Modifier.animateItem(),
                )
            }
            items(inFolder.size, key = { "fpl:${folder.id}:${inFolder[it].id}" }) { i ->
                PlaylistRow(
                    playlist = inFolder[i],
                    onOpen = { onOpen(inFolder[i].id) },
                    onMove = { onMoveToFolder(inFolder[i]) },
                    indented = true,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        items(root.size, key = { "pl:${root[it].id}" }) { i ->
            PlaylistRow(
                playlist = root[i],
                onOpen = { onOpen(root[i].id) },
                onMove = { onMoveToFolder(root[i]) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun NewFolderRow(onTap: () -> Unit, modifier: Modifier = Modifier) {
    PressableScale(onTap = onTap, pressedScale = 0.98f, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CreateNewFolder, null, tint = HarmonixColors.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(AppSpacing.md))
            Text(
                "New folder",
                color = HarmonixColors.White,
                fontWeight = FontWeight.SemiBold,
                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
            )
        }
    }
}

@Composable
private fun LikedSongsPlaylistCard(
    songCount: Int,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PressableScale(onTap = onOpen, pressedScale = 0.98f, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(AppRadius.sm))
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(
                                Color(0xFF450AF5),
                                Color(0xFF8E8EE5),
                                Color(0xFFB0D5E5),
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    "Liked Songs",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.size(2.dp))
                Text(
                    "Playlist · $songCount ${if (songCount == 1) "song" else "songs"}",
                    color = HarmonixColors.Subtle,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun FolderHeader(
    folder: PlaylistFolder,
    count: Int,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = AppSpacing.md, end = AppSpacing.xs, top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Folder, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(AppSpacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                folder.name,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
            )
            Text(
                "$count ${if (count == 1) "playlist" else "playlists"}",
                color = HarmonixColors.Subtle,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
        }
        Icon(
            Icons.Rounded.Edit, "Rename folder", tint = HarmonixColors.Faint,
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.full))
                .clickable(onClick = onRename)
                .padding(14.dp)
                .size(20.dp),
        )
        Icon(
            Icons.Rounded.DeleteOutline, "Delete folder", tint = HarmonixColors.Faint,
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.full))
                .clickable(onClick = onDelete)
                .padding(14.dp)
                .size(20.dp),
        )
    }
}

@Composable
private fun SongsTab(liked: List<Track>, sort: SortMode, player: PlayerViewModel) {
    if (liked.isEmpty()) {
        EmptyTab(Icons.Rounded.PlayArrow, "No liked songs", "Tap the heart on any song to save it here.")
        return
    }
    val sorted = when (sort) {
        SortMode.Alpha -> liked.sortedBy { it.title.lowercase() }
        SortMode.Recent -> liked // liked list is already most-recent-first
    }
    LazyColumn(modifier = Modifier.topFadingEdge(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.xs, bottom = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${liked.size} songs",
                    color = HarmonixColors.Subtle,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                )
                PillButton(Icons.Rounded.Shuffle, "Shuffle") {
                    player.playQueue(sorted, 0); player.toggleShuffle()
                }
                Spacer(Modifier.width(AppSpacing.xs))
                PillButton(Icons.Rounded.PlayArrow, "Play", filled = true) { player.playQueue(sorted, 0) }
            }
        }
        items(sorted.size, key = { "${sorted[it].source}:${sorted[it].id}" }) { i ->
            TrackTile(track = sorted[i], queue = sorted, index = i, modifier = Modifier.animateItem())
        }
    }
}

@Composable
private fun ArtistsTab(artists: List<com.nandu.harmonix.data.source.FollowedArtist>, onOpen: (String) -> Unit) {
    if (artists.isEmpty()) {
        EmptyTab(Icons.Rounded.Person, "No followed artists", "Open an artist and tap Follow to see them here.")
        return
    }
    LazyColumn(modifier = Modifier.topFadingEdge(), contentPadding = PaddingValues(bottom = 120.dp)) {
        items(artists.size, key = { "ar:${artists[it].name}" }) { i ->
            val a = artists[i]
            PressableScale(onTap = { onOpen(a.name) }, pressedScale = 0.98f, modifier = Modifier.animateItem()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(56.dp).clip(androidx.compose.foundation.shape.CircleShape)) {
                        CoverImage(url = a.imageUrl, modifier = Modifier.fillMaxSize(), radius = 999.dp)
                    }
                    Spacer(Modifier.width(AppSpacing.md))
                    Text(
                        a.name,
                        color = HarmonixColors.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                    )
                    Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun AlbumsTab(albums: List<com.nandu.harmonix.data.model.MovieAlbum>, onOpen: (com.nandu.harmonix.data.model.MovieAlbum) -> Unit) {
    if (albums.isEmpty()) {
        EmptyTab(Icons.Rounded.Album, "No saved albums", "Open an album and tap the bookmark to save it here.")
        return
    }
    LazyColumn(modifier = Modifier.topFadingEdge(), contentPadding = PaddingValues(bottom = 120.dp)) {
        items(albums.size, key = { "al:${albums[it].id}" }) { i ->
            val al = albums[i]
            PressableScale(onTap = { onOpen(al) }, pressedScale = 0.98f, modifier = Modifier.animateItem()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(url = al.imageUrl, modifier = Modifier.size(56.dp), radius = AppRadius.sm)
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(al.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                        if (al.subtitle.isNotBlank()) {
                            Spacer(Modifier.size(2.dp))
                            Text(al.subtitle, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun PodcastsTab(
    podcasts: List<FollowedPodcastShow>,
    onOpen: (String, String) -> Unit,
) {
    if (podcasts.isEmpty()) {
        EmptyTab(Icons.Rounded.Podcasts, "No followed podcasts", "Follow podcast shows to keep up with new episodes.")
        return
    }
    LazyColumn(modifier = Modifier.topFadingEdge(), contentPadding = PaddingValues(bottom = 120.dp)) {
        items(podcasts.size, key = { "pod:${podcasts[it].id}" }) { i ->
            val show = podcasts[i]
            PressableScale(onTap = { onOpen(show.id, show.title) }, pressedScale = 0.98f, modifier = Modifier.animateItem()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(url = show.imageUrl, modifier = Modifier.size(56.dp), radius = AppRadius.sm)
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(show.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.size(2.dp))
                        val subtitle = if (show.episodeCount > 0) "${show.publisher} • ${show.episodeCount} eps" else show.publisher
                        Text(subtitle, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun DownloadsTab(downloaded: List<Track>, downloadVm: DownloadViewModel) {
    val progress by downloadVm.progress.collectAsStateWithLifecycle()
    val activeIds by downloadVm.activeIds.collectAsStateWithLifecycle()

    if (downloaded.isEmpty() && activeIds.isEmpty()) {
        EmptyTab(Icons.Rounded.DownloadDone, "No downloads", "Download any song from its ⋯ menu to keep it offline.")
        return
    }
    LazyColumn(modifier = Modifier.topFadingEdge(), contentPadding = PaddingValues(bottom = 120.dp)) {
        // In-flight downloads first, with progress.
        val active = activeIds.toList()
        if (active.isNotEmpty()) {
            item { TabSectionLabel("Downloading · ${active.size}") }
            items(active.size, key = { "dl:${active[it]}" }) { i ->
                val id = active[i]
                DownloadingRow(progress[id] ?: 0f)
            }
        }
        if (downloaded.isNotEmpty()) {
            item { TabSectionLabel("Downloaded · ${downloaded.size}") }
            items(downloaded.size, key = { "${downloaded[it].source}:${downloaded[it].id}" }) { i ->
                TrackTile(track = downloaded[i], queue = downloaded, index = i, modifier = Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun HistoryTab(history: List<Track>, player: PlayerViewModel, onClear: () -> Unit) {
    if (history.isEmpty()) {
        EmptyTab(Icons.Rounded.History, "No history yet", "Songs you play show up here.")
        return
    }
    LazyColumn(modifier = Modifier.topFadingEdge(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.xs, bottom = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Recently played",
                    color = HarmonixColors.Subtle,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                )
                PressableScale(onTap = onClear, pressedScale = 0.94f, haptic = false) {
                    Text("Clear", color = HarmonixColors.AccentBright, fontWeight = FontWeight.SemiBold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(history.size, key = { "h:${history[it].source}:${history[it].id}:$it" }) { i ->
            TrackTile(track = history[i], queue = history, index = i, modifier = Modifier.animateItem())
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onTap: () -> Unit) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(AppRadius.full)
    // Fill + label crossfade instead of snapping; the active chip sits slightly larger.
    val bg by animateColorAsState(
        if (selected) HarmonixColors.White
        else if (glass) androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
        else HarmonixColors.SurfaceHi,
        label = "chipBg",
    )
    val fg by animateColorAsState(
        if (selected) Color.Black else HarmonixColors.White,
        label = "chipFg",
    )
    val scale by animateFloatAsState(if (selected) 1.05f else 1f, label = "chipScale")
    PressableScale(onTap = onTap, pressedScale = 0.94f, haptic = false) {
        Box(
            modifier = Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(shape)
                .then(
                    if (glass && !selected) Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.Button)
                    else Modifier
                )
                .background(bg)
                .padding(horizontal = AppSpacing.md, vertical = 8.dp),
        ) {
            Text(
                label,
                color = fg,
                fontWeight = FontWeight.SemiBold,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun TabSectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.sm, bottom = AppSpacing.xs),
        color = HarmonixColors.Subtle,
        fontWeight = FontWeight.Bold,
        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun DownloadingRow(progress: Float) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(AppRadius.sm))
                .background(HarmonixColors.SurfaceHi),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = HarmonixColors.Accent,
                trackColor = HarmonixColors.Border,
                modifier = Modifier.size(36.dp),
            )
            Icon(
                Icons.Rounded.Downloading,
                contentDescription = null,
                tint = HarmonixColors.Accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(AppSpacing.sm))
        Column(Modifier.weight(1f)) {
            Text("Downloading…", color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.size(4.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = HarmonixColors.Accent,
                trackColor = HarmonixColors.Border,
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
        }
        Spacer(Modifier.width(AppSpacing.sm))
        Text("${(progress * 100).toInt()}%", color = HarmonixColors.Subtle, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EmptyTab(icon: ImageVector, title: String, subtitle: String) {
    // Gentle spring entrance so the empty state eases in rather than snapping.
    val reduced = com.nandu.harmonix.ui.components.LocalReducedMotion.current
    val enter = remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) enter.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = androidx.compose.animation.core.Spring.StiffnessLow))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(AppSpacing.xl)
                .graphicsLayer {
                    alpha = enter.value
                    val s = 0.85f + 0.15f * enter.value
                    scaleX = s; scaleY = s
                },
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(AppRadius.full))
                    .background(HarmonixColors.SurfaceHi),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(46.dp))
            }
            Spacer(Modifier.height(AppSpacing.md))
            Text(title, color = HarmonixColors.White, fontWeight = FontWeight.ExtraBold, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(AppSpacing.xxs))
            Text(subtitle, color = HarmonixColors.Subtle, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: CustomPlaylist,
    onOpen: () -> Unit,
    onMove: (() -> Unit)? = null,
    indented: Boolean = false,
    modifier: Modifier = Modifier,
) {
    PressableScale(onTap = onOpen, pressedScale = 0.98f, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (indented) AppSpacing.md + AppSpacing.lg else AppSpacing.md, end = AppSpacing.xs, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = playlist.coverUrl ?: playlist.tracks.firstOrNull()?.imageUrl
            if (cover != null) {
                CoverImage(url = cover, modifier = Modifier.size(56.dp), radius = AppRadius.sm)
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(AppRadius.sm))
                        .background(HarmonixColors.SurfaceHi),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = HarmonixColors.Accent, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.size(2.dp))
                val subtitle = if (playlist.isOnline && playlist.description.isNotBlank() && !playlist.description.contains("song", ignoreCase = true)) {
                    "Playlist • ${playlist.description}"
                } else {
                    "Playlist • ${playlist.tracks.size} ${if (playlist.tracks.size == 1) "song" else "songs"}"
                }
                Text(
                    subtitle,
                    color = HarmonixColors.Subtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
            if (onMove != null) {
                Icon(
                    Icons.AutoMirrored.Rounded.DriveFileMove, "Move to folder", tint = HarmonixColors.Faint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppRadius.full))
                        .clickable(onClick = onMove)
                        .padding(14.dp)
                        .size(20.dp),
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun PillButton(icon: ImageVector, label: String, filled: Boolean = false, onTap: () -> Unit) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(AppRadius.full)
    val bg = if (filled) HarmonixColors.Accent
    else if (glass) androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
    else HarmonixColors.SurfaceHi
    val fg = if (filled) Color.White else HarmonixColors.White
    val iconTint = if (filled) Color.White else HarmonixColors.Accent
    PressableScale(onTap = onTap, pressedScale = 0.92f) {
        Row(
            modifier = Modifier
                .clip(shape)
                .then(
                    if (glass && !filled) Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.Button)
                    else Modifier
                )
                .background(bg)
                .padding(horizontal = AppSpacing.md, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = fg, fontWeight = FontWeight.Bold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CreatePlaylistDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue("")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
        titleContentColor = HarmonixColors.White,
        title = { Text("New playlist", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Playlist name", color = HarmonixColors.Faint) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = HarmonixColors.White,
                    unfocusedTextColor = HarmonixColors.White,
                    cursorColor = HarmonixColors.Accent,
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.Border,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { val n = text.text.trim(); if (n.isNotEmpty()) onConfirm(n) }) {
                Text("Create", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = HarmonixColors.White) } },
    )
}

/** Reusable single-field text dialog for creating/renaming folders. */
@Composable
private fun TextInputDialog(
    title: String,
    placeholder: String,
    confirmLabel: String,
    initial: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(TextFieldValue(initial, selection = androidx.compose.ui.text.TextRange(initial.length))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
        titleContentColor = HarmonixColors.White,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(placeholder, color = HarmonixColors.Faint) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = HarmonixColors.White,
                    unfocusedTextColor = HarmonixColors.White,
                    cursorColor = HarmonixColors.Accent,
                    focusedBorderColor = HarmonixColors.Accent,
                    unfocusedBorderColor = HarmonixColors.Border,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { val n = text.text.trim(); if (n.isNotEmpty()) onConfirm(n) }) {
                Text(confirmLabel, color = HarmonixColors.Accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = HarmonixColors.White) } },
    )
}

/** Picks a destination folder for a playlist, or removes it from its current folder. */
@Composable
private fun MoveToFolderDialog(
    playlist: CustomPlaylist,
    folders: List<PlaylistFolder>,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceAlt,
        titleContentColor = HarmonixColors.White,
        title = { Text("Move to folder", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                if (playlist.folderId != null) {
                    FolderPickRow(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Remove from folder",
                        selected = false,
                        onTap = { onSelect(null) },
                    )
                }
                if (folders.isEmpty() && playlist.folderId == null) {
                    Text(
                        "No folders yet. Create one from your library first.",
                        color = HarmonixColors.Subtle,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    )
                }
                folders.sortedBy { it.name.lowercase() }.forEach { folder ->
                    FolderPickRow(
                        icon = Icons.Rounded.Folder,
                        label = folder.name,
                        selected = playlist.folderId == folder.id,
                        onTap = { onSelect(folder.id) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = HarmonixColors.White) } },
    )
}

@Composable
private fun FolderPickRow(icon: ImageVector, label: String, selected: Boolean, onTap: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.sm))
            .clickable(onClick = onTap)
            .padding(horizontal = AppSpacing.sm, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) HarmonixColors.Accent else HarmonixColors.Subtle, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(AppSpacing.md))
        Text(
            label,
            color = if (selected) HarmonixColors.Accent else HarmonixColors.White,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
        )
        if (selected) Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Accent, modifier = Modifier.size(20.dp))
    }
}
