package com.nandu.harmonix.ui.artist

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Artist page (best-effort). Header = artist name over a frosted blow-up of the top track's
 * artwork; Play/Shuffle act on the aggregated popular-tracks list; then a Popular section
 * ([TrackTile] rows) and an Albums shelf (tap → [onOpenAlbum]). Data comes from
 * [ArtistViewModel] → [com.nandu.harmonix.data.source.ArtistRepository].
 */
@Composable
fun ArtistScreen(
    onBack: () -> Unit,
    onOpenAlbum: (MovieAlbum) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArtistViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
    follow: com.nandu.harmonix.ui.library.FollowViewModel = hiltViewModel(),
) {
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val followed by follow.artists.collectAsStateWithLifecycle()
    val tracks = catalog.tracks
    val heroArt = tracks.firstOrNull()?.imageUrl
    val isFollowing = followed.any { it.name.equals(catalog.name.trim(), ignoreCase = true) }

    Box(modifier = modifier.fillMaxSize().background(HarmonixColors.Background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp),
        ) {
            // Header.
            item {
                Box(Modifier.fillMaxWidth().height(320.dp)) {
                    if (heroArt != null) {
                        CoverImage(url = heroArt, modifier = Modifier.fillMaxSize().blur(48.dp), radius = 0.dp)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.45f),
                                    0.5f to Color.Black.copy(alpha = 0.25f),
                                    1f to HarmonixColors.Background,
                                ),
                            ),
                    )
                    // Back button pinned safely at top with statusBarsPadding.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    ) {
                        PressableScale(onTap = onBack, haptic = false) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(AppRadius.full))
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    // Artist info pinned cleanly to bottom without header overlap.
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Verified, "Verified", tint = HarmonixColors.Accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "VERIFIED ARTIST",
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.5.sp,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            catalog.name,
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = if (catalog.name.length > 20) 28.sp else 34.sp,
                            lineHeight = if (catalog.name.length > 20) 32.sp else 38.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (tracks.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${tracks.size} popular songs",
                                color = HarmonixColors.Subtle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Actions - in a non-wrapping horizontally scrollable row to prevent any collisions across any screen width or font size.
            if (tracks.isNotEmpty()) {
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm),
                        contentPadding = PaddingValues(horizontal = AppSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item {
                            ActionPill(Icons.Rounded.PlayArrow, "Play", filled = true) { player.playQueue(tracks, 0) }
                        }
                        item {
                            ActionPill(Icons.Rounded.Shuffle, "Shuffle") { player.playQueue(tracks, 0); player.toggleShuffle() }
                        }
                        item {
                            ActionPill(
                                if (isFollowing) Icons.Rounded.Check else Icons.Rounded.Add,
                                if (isFollowing) "Following" else "Follow",
                                filled = isFollowing,
                            ) { follow.toggleFollow(catalog.name, heroArt) }
                        }
                        item {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            ActionPill(Icons.Rounded.Share, "Share") {
                                com.nandu.harmonix.util.Share.artist(context, catalog.name)
                            }
                        }
                    }
                }
            }

            // Loading.
            if (loading && tracks.isEmpty()) {
                item {
                    com.nandu.harmonix.ui.components.TrackListSkeleton(count = 8)
                }
            }

            // Albums shelf.
            if (catalog.albums.isNotEmpty()) {
                item { SectionHeader("Albums") }
                item {
                    LazyRow(
                        modifier = Modifier.height(196.dp),
                        contentPadding = PaddingValues(horizontal = AppSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    ) {
                        items(catalog.albums.size, key = { catalog.albums[it].id }) { i ->
                            val album = catalog.albums[i]
                            PressableScale(onTap = { onOpenAlbum(album) }, pressedScale = 0.95f) {
                                Column(Modifier.width(140.dp)) {
                                    CoverImage(url = album.imageUrl, modifier = Modifier.size(140.dp), radius = AppRadius.sm)
                                    Spacer(Modifier.height(AppSpacing.xs))
                                    Text(album.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                                    Text(album.subtitle, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            // Popular tracks.
            if (tracks.isNotEmpty()) {
                item { SectionHeader("Popular") }
                items(tracks.size, key = { "${tracks[it].source}:${tracks[it].id}:$it" }) { i ->
                    TrackTile(track = tracks[i], queue = tracks, index = i, showIndex = true, modifier = Modifier.animateItem())
                }
            }

            // Empty (finished loading, nothing found).
            if (!loading && tracks.isEmpty() && catalog.albums.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), contentAlignment = Alignment.Center) {
                        Text("No results for \"${catalog.name}\"", color = HarmonixColors.Subtle)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.md, bottom = AppSpacing.xs),
        color = HarmonixColors.White,
        fontWeight = FontWeight.Bold,
        style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun ActionPill(icon: ImageVector, label: String, filled: Boolean = false, onTap: () -> Unit) {
    val bg = if (filled) HarmonixColors.Accent else HarmonixColors.SurfaceHi
    val fg = if (filled) Color.White else HarmonixColors.White
    val iconTint = if (filled) Color.White else HarmonixColors.Accent
    PressableScale(onTap = onTap, pressedScale = 0.92f) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.full))
                .background(bg)
                .padding(horizontal = AppSpacing.lg, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = fg, fontWeight = FontWeight.Bold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        }
    }
}
