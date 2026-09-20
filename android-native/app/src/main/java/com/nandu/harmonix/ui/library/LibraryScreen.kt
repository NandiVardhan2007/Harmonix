package com.nandu.harmonix.ui.library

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Library. Ports `library_screen.dart`, extended so **custom + imported playlists are
 * visible and openable** — previously the screen showed only Liked Songs, so playlists
 * created by the importer (`createPlaylistWithTracks`) appeared nowhere. Now: a Playlists
 * section (each row opens [PlaylistScreen] via [onOpenPlaylist]) sits above the Liked list.
 *
 * Empty state only shows when there is genuinely nothing (no liked songs AND no playlists).
 */
@Composable
fun LibraryScreen(
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
    library: LibraryViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
) {
    val liked by library.liked.collectAsStateWithLifecycle()
    val playlists by library.playlists.collectAsStateWithLifecycle()

    if (liked.isEmpty() && playlists.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(HarmonixColors.Background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .clip(RoundedCornerShape(AppRadius.full))
                        .background(HarmonixColors.SurfaceHi),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.LibraryMusic,
                        null,
                        tint = HarmonixColors.Subtle,
                        modifier = Modifier.size(56.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    "Your library is empty",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.ExtraBold,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(AppSpacing.xs))
                Text("Like songs or import a playlist to see them here.", color = HarmonixColors.Subtle)
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item {
            Text(
                "Your Library",
                color = HarmonixColors.White,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(start = AppSpacing.md, top = AppSpacing.md, bottom = AppSpacing.xs),
                style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
            )
        }

        // ---- Playlists (custom + imported) -------------------------------------------
        if (playlists.isNotEmpty()) {
            item {
                SectionHeader("Playlists", "${playlists.size}")
            }
            items(playlists.size, key = { "pl:${playlists[it].id}" }) { i ->
                PlaylistRow(playlist = playlists[i], onOpen = { onOpenPlaylist(playlists[i].id) })
            }
        }

        // ---- Liked Songs -------------------------------------------------------------
        if (liked.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.md, bottom = AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Liked Songs · ${liked.size}",
                        color = HarmonixColors.White,
                        fontWeight = FontWeight.Bold,
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.weight(1f))
                    PillButton(Icons.Rounded.Shuffle, "Shuffle") {
                        player.playQueue(liked, 0)
                        player.toggleShuffle()
                    }
                    Spacer(Modifier.width(AppSpacing.xs))
                    PillButton(Icons.Rounded.PlayArrow, "Play", filled = true) {
                        player.playQueue(liked, 0)
                    }
                }
            }
            items(liked.size, key = { "${liked[it].source}:${liked[it].id}" }) { i ->
                TrackTile(track = liked[i], queue = liked, index = i)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.xs, bottom = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = HarmonixColors.White,
            fontWeight = FontWeight.Bold,
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.width(AppSpacing.xs))
        Text(
            count,
            color = HarmonixColors.Faint,
            fontWeight = FontWeight.SemiBold,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun PlaylistRow(playlist: CustomPlaylist, onOpen: () -> Unit) {
    PressableScale(onTap = onOpen, pressedScale = 0.98f) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = playlist.tracks.firstOrNull()?.imageUrl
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
                Text(
                    "${playlist.tracks.size} ${if (playlist.tracks.size == 1) "song" else "songs"}",
                    color = HarmonixColors.Subtle,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun PillButton(icon: ImageVector, label: String, filled: Boolean = false, onTap: () -> Unit) {
    val bg = if (filled) HarmonixColors.Accent else HarmonixColors.SurfaceHi
    val fg = if (filled) Color.White else HarmonixColors.White
    val iconTint = if (filled) Color.White else HarmonixColors.Accent
    PressableScale(onTap = onTap, pressedScale = 0.92f) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.full))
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
