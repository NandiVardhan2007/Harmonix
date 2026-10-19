package com.nandu.harmonix.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToPhotos
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.ui.downloads.DownloadViewModel
import com.nandu.harmonix.ui.library.LibraryViewModel
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.util.Share

/**
 * Shows a transient message. Provided at the app root over a shared SnackbarHost so the
 * deeply-nested [TrackTile]/sheets can surface the same SnackBars the Flutter app did
 * via `ScaffoldMessenger`. Default is a no-op (safe for previews).
 */
val LocalSnackbar = staticCompositionLocalOf<(String) -> Unit> { {} }

/**
 * Opens the shared track-options / add-to-playlist sheets from anywhere. Ports the
 * Flutter `TrackTile.showTrackOptionsSheet` static method (called by both TrackTile and
 * the Now-Playing top bar). Provided at root; [TrackSheets] renders the sheets.
 */
val LocalTrackSheets = staticCompositionLocalOf<TrackSheetController> {
    error("LocalTrackSheets not provided")
}

class TrackSheetController {
    var optionsTarget by mutableStateOf<TrackSheetTarget?>(null)
        internal set
    var addToPlaylistTarget by mutableStateOf<Track?>(null)
        internal set
    var infoTarget by mutableStateOf<Track?>(null)
        internal set
    var creditsTarget by mutableStateOf<Track?>(null)
        internal set

    /** Open the options sheet for [track]; [onRemove] adds "Remove from this list". */
    fun showOptions(track: Track, onRemove: (() -> Unit)? = null) {
        optionsTarget = TrackSheetTarget(track, onRemove)
    }

    /** Open the Spotify-style credits sheet for [track]. */
    fun showCredits(track: Track) {
        creditsTarget = track
    }
}

data class TrackSheetTarget(val track: Track, val onRemove: (() -> Unit)?)

@Composable
fun rememberTrackSheetController(): TrackSheetController = remember { TrackSheetController() }

/**
 * Renders the options + add-to-playlist modal sheets driven by [controller]. Place once
 * at the app root inside the [LocalTrackSheets]/[LocalSnackbar] providers.
 *
 * Deferred to later stages (need infrastructure that doesn't exist yet): the "Download
 * Song" item (Stage 7 downloads) and "Smart Replace" (needs UnifiedMusicResolver). The
 * remaining items — Play Next, Save/Remove Liked, Add to Playlist, Remove-from-list —
 * are faithful to the Flutter sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackSheets(
    controller: TrackSheetController,
    onGoToArtist: (String) -> Unit = {},
    library: LibraryViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    downloadVm: DownloadViewModel = hiltViewModel(),
) {
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val liked by library.liked.collectAsStateWithLifecycle()
    val playlists by library.playlists.collectAsStateWithLifecycle()
    val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
    val activeIds by downloadVm.activeIds.collectAsStateWithLifecycle()
    val downloadProgress by downloadVm.progress.collectAsStateWithLifecycle()

    val optionsTarget = controller.optionsTarget
    if (optionsTarget != null) {
        val track = optionsTarget.track
        val isLiked = liked.any { it.id == track.id } // id-only, matches Flutter sheet
        ModalBottomSheet(
            onDismissRequest = { controller.optionsTarget = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = HarmonixColors.SurfaceAlt,
        ) {
            Column(Modifier.padding(bottom = AppSpacing.md)) {
                // Header: cover + title + artist.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(url = track.imageUrl, modifier = Modifier.size(48.dp), radius = AppRadius.sm)
                    Spacer(Modifier.width(AppSpacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track.title, color = HarmonixColors.White,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            track.artist, color = HarmonixColors.Subtle,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                SheetItem(
                    icon = Icons.Rounded.QueuePlayNext,
                    iconTint = HarmonixColors.Accent,
                    title = "Play Next in Queue",
                    subtitle = "Insert right after currently playing song",
                ) {
                    controller.optionsTarget = null
                    player.playNext(track)
                    snackbar("Playing next: \"${track.title}\"")
                }

                SheetItem(
                    icon = Icons.Rounded.Radio,
                    iconTint = HarmonixColors.White,
                    title = "Start Radio",
                    subtitle = "Endless mix of songs like this one",
                ) {
                    controller.optionsTarget = null
                    player.startRadio(track)
                    snackbar("Starting radio: \"${track.title}\"")
                }

                SheetItem(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    iconTint = if (isLiked) HarmonixColors.Accent else HarmonixColors.White,
                    title = if (isLiked) "Remove from Liked Songs" else "Save to Liked Songs",
                    subtitle = if (isLiked) "Saved in your Liked Songs library" else "Save to Liked Songs",
                    subtitleTint = if (isLiked) HarmonixColors.Accent else HarmonixColors.Subtle,
                ) {
                    controller.optionsTarget = null
                    library.toggleLike(track)
                }

                SheetItem(
                    icon = Icons.Outlined.AddToPhotos,
                    iconTint = HarmonixColors.White,
                    title = "Add to Playlist",
                    subtitle = "Add to a custom playlist collection",
                ) {
                    controller.optionsTarget = null
                    controller.addToPlaylistTarget = track
                }

                // Download for offline — mirrors the Flutter options sheet's download item.
                val isDownloaded = downloads.containsKey(track.id)
                val isDownloading = activeIds.contains(track.id)
                val pct = ((downloadProgress[track.id] ?: 0f) * 100).toInt()
                SheetItem(
                    icon = when {
                        isDownloaded -> Icons.Rounded.DownloadDone
                        isDownloading -> Icons.Rounded.Downloading
                        else -> Icons.Rounded.Download
                    },
                    iconTint = if (isDownloaded) HarmonixColors.Accent else HarmonixColors.White,
                    title = when {
                        isDownloaded -> "Remove Download"
                        isDownloading -> "Cancel download"
                        else -> "Download Song"
                    },
                    subtitle = when {
                        isDownloaded -> "Saved for offline playback"
                        isDownloading -> "Downloading $pct% — tap to cancel"
                        else -> "Save audio, cover & synced lyrics offline"
                    },
                    subtitleTint = if (isDownloaded) HarmonixColors.Accent else HarmonixColors.Subtle,
                ) {
                    controller.optionsTarget = null
                    when {
                        isDownloaded -> {
                            downloadVm.delete(track.id)
                            snackbar("Removed download: \"${track.title}\"")
                        }
                        isDownloading -> {
                            downloadVm.cancel(track.id)
                            snackbar("Cancelled download: \"${track.title}\"")
                        }
                        else -> {
                            downloadVm.download(track)
                            snackbar("Downloading \"${track.title}\"")
                        }
                    }
                }

                if (track.artist.isNotBlank()) {
                    SheetItem(
                        icon = Icons.Rounded.Person,
                        iconTint = HarmonixColors.White,
                        title = "Go to Artist",
                        subtitle = track.artist,
                    ) {
                        controller.optionsTarget = null
                        onGoToArtist(track.artist)
                    }
                }

                SheetItem(
                    icon = Icons.Rounded.Share,
                    iconTint = HarmonixColors.White,
                    title = "Share",
                    subtitle = "Send this song to friends",
                ) {
                    controller.optionsTarget = null
                    Share.track(context, track)
                }

                SheetItem(
                    icon = Icons.Rounded.Person,
                    iconTint = HarmonixColors.White,
                    title = "Show Credits",
                    subtitle = "Performers, songwriters, producers & label",
                ) {
                    controller.optionsTarget = null
                    controller.creditsTarget = track
                }

                SheetItem(
                    icon = Icons.Outlined.Info,
                    iconTint = HarmonixColors.White,
                    title = "Song Info",
                    subtitle = "Title, artist, album, duration & source",
                ) {
                    controller.optionsTarget = null
                    controller.infoTarget = track
                }

                val onRemove = optionsTarget.onRemove
                if (onRemove != null) {
                    SheetItem(
                        icon = Icons.Rounded.DeleteOutline,
                        iconTint = HarmonixColors.Accent,
                        title = "Remove from this list",
                        titleTint = HarmonixColors.Accent,
                    ) {
                        controller.optionsTarget = null
                        onRemove()
                    }
                }
            }
        }
    }

    val addTarget = controller.addToPlaylistTarget
    if (addTarget != null) {
        ModalBottomSheet(
            onDismissRequest = { controller.addToPlaylistTarget = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = HarmonixColors.SurfaceAlt,
        ) {
            Column(Modifier.padding(top = AppSpacing.xs, bottom = AppSpacing.md)) {
                Text(
                    "Add to Playlist",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
                if (playlists.isEmpty()) {
                    Text(
                        "No custom playlists created yet.\nCreate one from your Library tab!",
                        color = HarmonixColors.Subtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.xl),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                } else {
                    Column(
                        Modifier
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        playlists.forEach { p ->
                            val alreadyIn = p.tracks.any { it.id == addTarget.id }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (alreadyIn) library.removeTrackFromPlaylist(p.id, addTarget.id)
                                        else library.addTrackToPlaylist(p.id, addTarget)
                                        controller.addToPlaylistTarget = null
                                    }
                                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(AppRadius.sm))
                                        .background(HarmonixColors.Surface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = HarmonixColors.Accent, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(AppSpacing.sm))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${p.tracks.size} tracks", color = HarmonixColors.Subtle, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                                }
                                Icon(
                                    imageVector = if (alreadyIn) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                                    contentDescription = null,
                                    tint = if (alreadyIn) HarmonixColors.Accent else HarmonixColors.Subtle,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val infoTarget = controller.infoTarget
    if (infoTarget != null) {
        val isDownloaded = downloads.containsKey(infoTarget.id)
        ModalBottomSheet(
            onDismissRequest = { controller.infoTarget = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = HarmonixColors.SurfaceAlt,
        ) {
            Column(Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs).padding(bottom = AppSpacing.lg)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(url = infoTarget.imageUrl, modifier = Modifier.size(64.dp), radius = AppRadius.sm)
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(infoTarget.title, color = HarmonixColors.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(infoTarget.artist, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.size(AppSpacing.sm))
                InfoRow("Artist", infoTarget.artist)
                infoTarget.album?.takeIf { it.isNotBlank() }?.let { InfoRow("Album", it) }
                infoTarget.durationMs?.let { InfoRow("Duration", formatDuration(it)) }
                infoTarget.year?.takeIf { it.isNotBlank() }?.let { InfoRow("Year", it) }
                InfoRow("Source", sourceLabel(infoTarget.source))
                InfoRow("Offline", if (isDownloaded) "Downloaded" else "Streaming")
            }
        }
    }

    val creditsTarget = controller.creditsTarget
    if (creditsTarget != null) {
        ModalBottomSheet(
            onDismissRequest = { controller.creditsTarget = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = HarmonixColors.SurfaceAlt,
        ) {
            Column(
                Modifier
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs)
                    .padding(bottom = AppSpacing.xl)
            ) {
                Text(
                    "Credits",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = AppSpacing.md)
                )

                // Track Summary Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(url = creditsTarget.imageUrl, modifier = Modifier.size(56.dp), radius = AppRadius.sm)
                    Spacer(Modifier.width(AppSpacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(creditsTarget.title, color = HarmonixColors.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(creditsTarget.artist, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                val singers = creditsTarget.singers?.takeIf { it.isNotBlank() } ?: creditsTarget.artist
                CreditSection("Performed by", singers, "Main Artist & Vocals")

                creditsTarget.lyricists?.takeIf { it.isNotBlank() }?.let {
                    CreditSection("Written by", it, "Author & Songwriter")
                }

                creditsTarget.composers?.takeIf { it.isNotBlank() }?.let {
                    CreditSection("Produced by", it, "Music Director & Producer")
                }

                val label = creditsTarget.label?.takeIf { it.isNotBlank() } ?: sourceLabel(creditsTarget.source)
                val copyright = creditsTarget.copyright?.takeIf { it.isNotBlank() }
                    ?: "Provided via ${sourceLabel(creditsTarget.source)}"
                CreditSection("Source & Rights", label, copyright)
            }
        }
    }
}

@Composable
private fun CreditSection(role: String, names: String, detail: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.sm)
    ) {
        Text(
            text = role,
            color = HarmonixColors.White,
            fontWeight = FontWeight.Bold,
            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = names,
            color = HarmonixColors.Accent,
            fontWeight = FontWeight.SemiBold,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = detail,
            color = HarmonixColors.Subtle,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, color = HarmonixColors.Faint, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(96.dp), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        Text(value, color = HarmonixColors.White, modifier = Modifier.weight(1f), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "—"
    val totalSec = ms / 1000
    val m = totalSec / 60
    val s = (totalSec % 60).toString().padStart(2, '0')
    return "$m:$s"
}

private fun sourceLabel(source: String): String = when (source.lowercase()) {
    "saavn" -> "JioSaavn"
    "youtube" -> "YouTube Music"
    "audius" -> "Audius"
    "local" -> "On this device"
    else -> source.replaceFirstChar { it.uppercase() }
}

@Composable
private fun SheetItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    titleTint: Color = HarmonixColors.White,
    subtitleTint: Color = HarmonixColors.Subtle,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleTint, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, color = subtitleTint, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        }
    }
}
