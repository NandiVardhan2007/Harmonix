package com.nandu.harmonix.ui.stats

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Listening Stats — a local "Wrapped"-style summary built from [StatsRepository] play
 * counts: lifetime totals, most-played songs, and most-played artists. Zero telemetry: all
 * counts live on-device only. Monochrome YT-Music surface; artwork carries the colour.
 */
@Composable
fun StatsScreen(
    onOpenArtist: (String) -> Unit,
    onBack: () -> Unit,
    onShareStats: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val topTracks by viewModel.topTracks.collectAsStateWithLifecycle()
    val topArtists by viewModel.topArtists.collectAsStateWithLifecycle()
    val totalPlays by viewModel.totalPlays.collectAsStateWithLifecycle()
    val uniqueTracks by viewModel.uniqueTracks.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressableScale(onTap = onBack, haptic = false) {
                Box(Modifier.padding(10.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = HarmonixColors.White, modifier = Modifier.size(22.dp))
                }
            }
            Text("Your stats", color = HarmonixColors.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Spacer(Modifier.weight(1f))
            if (totalPlays > 0) {
                PressableScale(onTap = onShareStats, haptic = false) {
                    Box(Modifier.padding(10.dp)) {
                        Icon(Icons.Rounded.IosShare, "Share your stats", tint = HarmonixColors.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        if (totalPlays == 0) {
            EmptyStats()
            return@Column
        }

        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    StatCard("Plays", totalPlays.toString(), Modifier.weight(1f))
                    StatCard("Songs", uniqueTracks.toString(), Modifier.weight(1f))
                }
            }

            if (topTracks.isNotEmpty()) {
                item { SectionHeader("Top songs") }
                items(topTracks.size, key = { "${topTracks[it].source}:${topTracks[it].id}:$it" }) { i ->
                    TrackTile(track = topTracks[i], queue = topTracks, index = i, showIndex = true, modifier = Modifier.animateItem())
                }
            }

            if (topArtists.isNotEmpty()) {
                item { SectionHeader("Top artists") }
                items(topArtists.size, key = { topArtists[it].name }) { i ->
                    val a = topArtists[i]
                    ArtistStatRow(rank = i + 1, artist = a, onTap = { onOpenArtist(a.name) })
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppRadius.md))
            .background(HarmonixColors.SurfaceAlt)
            .padding(vertical = AppSpacing.md, horizontal = AppSpacing.md),
    ) {
        Text(value, color = HarmonixColors.White, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
        Spacer(Modifier.height(2.dp))
        Text(label, color = HarmonixColors.Subtle, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        color = HarmonixColors.White,
        fontWeight = FontWeight.Bold,
        style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun ArtistStatRow(rank: Int, artist: ArtistStat, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.97f, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$rank",
                color = HarmonixColors.Faint,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(28.dp),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
            CoverImage(url = artist.imageUrl, modifier = Modifier.size(48.dp).clip(CircleShape), radius = 24.dp)
            Spacer(Modifier.width(AppSpacing.sm))
            Column(Modifier.weight(1f)) {
                Text(artist.name, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.size(2.dp))
                Text("${artist.plays} plays", color = HarmonixColors.Subtle, maxLines = 1, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun EmptyStats() {
    Column(
        modifier = Modifier.fillMaxSize().padding(AppSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.BarChart, null, tint = HarmonixColors.Faint, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(AppSpacing.md))
        Text("No listening yet", color = HarmonixColors.White, fontWeight = FontWeight.Bold, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(AppSpacing.xs))
        Text(
            "Play some songs and your top tracks and artists will show up here.",
            color = HarmonixColors.Subtle,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        )
    }
}
