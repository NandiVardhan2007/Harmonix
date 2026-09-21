package com.nandu.harmonix.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Collection
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.CollectionRepository
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import kotlin.math.ceil
import kotlin.math.min

/**
 * Home ("Listen"). Direct port of `home_screen.dart`: a quiet monochrome greeting header,
 * the YTM mood-chip row, a paging "Quick picks" grid, "Trending now" + "Made for you"
 * artwork shelves, and "The countdown" full list. Artwork carries all the colour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenCollection: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
) {
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val trending by viewModel.trending.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val shelfCollections = viewModel.madeForYou.ifEmpty { viewModel.collections }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { viewModel.refresh() },
        modifier = modifier.fillMaxWidth().background(HarmonixColors.Background),
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .background(HarmonixColors.Background),
        contentPadding = PaddingValues(top = AppSpacing.xs, bottom = 24.dp),
    ) {
        // Greeting header + settings.
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppSpacing.md, end = AppSpacing.xs, top = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = greeting(userName),
                    modifier = Modifier.weight(1f),
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, "Settings", tint = HarmonixColors.White)
                }
            }
        }

        // Mood / genre chips.
        item {
            LazyRow(
                modifier = Modifier.padding(top = AppSpacing.xs),
                contentPadding = PaddingValues(horizontal = AppSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                items(viewModel.collections, key = { it.id }) { c ->
                    MoodChip(c.title) { onOpenCollection(c.id) }
                }
            }
        }

        item { Spacer(Modifier.height(AppSpacing.lg)) }

        // Recently played (only if there's history).
        if (recentlyPlayed.isNotEmpty()) {
            item { ShelfHeader("Recently played") }
            item { Spacer(Modifier.height(AppSpacing.md)) }
            item {
                TrackArtShelf(
                    tracks = recentlyPlayed.take(12),
                    onPlay = { list, i -> player.playQueue(list, i) },
                )
            }
            item { Spacer(Modifier.height(AppSpacing.xl)) }
        }

        // Quick picks.
        item { ShelfHeader("Quick picks") }
        item { Spacer(Modifier.height(AppSpacing.sm)) }
        item {
            when (val t = trending) {
                is Async.Data -> QuickPicksPager(
                    tracks = t.value.take(12),
                    onPlay = { list, i -> player.playQueue(list, i) },
                )
                is Async.Loading -> QuickPicksSkeleton()
                is Async.Error -> ShelfError(message = t.message, onRetry = { viewModel.loadTrending() })
            }
        }

        item { Spacer(Modifier.height(AppSpacing.xl)) }

        // Trending now shelf.
        item { ShelfHeader("Trending now") }
        item { Spacer(Modifier.height(AppSpacing.md)) }
        item {
            when (val t = trending) {
                is Async.Data -> TrackArtShelf(
                    tracks = t.value.take(12),
                    onPlay = { list, i -> player.playQueue(list, i) },
                )
                is Async.Loading -> ShelfSkeleton()
                is Async.Error -> ShelfError(message = t.message, onRetry = { viewModel.loadTrending() })
            }
        }

        item { Spacer(Modifier.height(AppSpacing.xl)) }

        // Made for you shelf.
        item { ShelfHeader("Made for you") }
        item { Spacer(Modifier.height(AppSpacing.md)) }
        item {
            CollectionArtShelf(
                collections = shelfCollections,
                collectionRepository = viewModel.collectionRepository,
                onOpen = onOpenCollection,
            )
        }

        item { Spacer(Modifier.height(AppSpacing.xl)) }

        // The countdown — full trending list (max 20).
        item { ShelfHeader("The countdown") }
        item { Spacer(Modifier.height(AppSpacing.sm)) }
        when (val t = trending) {
            is Async.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(AppSpacing.xl), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HarmonixColors.Accent)
                }
            }
            is Async.Error -> item {
                Text(
                    "Could not load: ${t.message}",
                    color = HarmonixColors.Faint,
                    modifier = Modifier.padding(AppSpacing.md),
                )
            }
            is Async.Data -> {
                val list = t.value
                items(minOf(list.size, 20), key = { list[it].let { tr -> "${tr.source}:${tr.id}:$it" } }) { i ->
                    TrackTile(track = list[i], queue = list, index = i, showIndex = true, modifier = Modifier.animateItem())
                }
            }
        }
    }
    }
}

/** Inline error state for a shelf: message + a Retry pill. */
@Composable
private fun ShelfError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Couldn't load. $message",
            color = HarmonixColors.Subtle,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(AppSpacing.sm))
        PressableScale(onTap = onRetry, pressedScale = 0.94f) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(AppRadius.full))
                    .background(HarmonixColors.SurfaceHi)
                    .padding(horizontal = AppSpacing.lg, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Retry",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.SemiBold,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun greeting(userName: String): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val timeStr = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
    return if (userName.isNotEmpty()) "$timeStr, $userName" else timeStr
}

@Composable
private fun ShelfHeader(title: String) {
    Text(
        title,
        modifier = Modifier.padding(horizontal = AppSpacing.md),
        color = HarmonixColors.White,
        fontWeight = FontWeight.Bold,
        style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun MoodChip(title: String, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.94f) {
        Box(
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(AppRadius.full))
                .background(HarmonixColors.SurfaceHi)
                .padding(horizontal = AppSpacing.md),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.SemiBold,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Horizontally-paging grid of 4 compact track rows per page (viewport ~0.92, matches Flutter). */
@Composable
private fun QuickPicksPager(tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit) {
    if (tracks.isEmpty()) return
    val rowsPerPage = 4
    val rowHeight = 60.dp
    val pageCount = ceil(tracks.size / rowsPerPage.toFloat()).toInt()
    val pagerState = rememberPagerState(pageCount = { pageCount })
    // Each page fills 92% of the viewport so the next page peeks in — Flutter's viewportFraction.
    val pageSize = remember {
        object : PageSize {
            override fun Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int): Int =
                (availableSpace * 0.92f).toInt()
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.height(rowHeight * rowsPerPage),
        pageSize = pageSize,
        contentPadding = PaddingValues(start = AppSpacing.md),
        pageSpacing = AppSpacing.xs,
    ) { page ->
        val start = page * rowsPerPage
        val end = min(start + rowsPerPage, tracks.size)
        Column(Modifier.fillMaxWidth()) {
            for (i in start until end) {
                Box(Modifier.height(rowHeight)) {
                    QuickPickRow(track = tracks[i]) { onPlay(tracks, i) }
                }
            }
        }
    }
}

@Composable
private fun QuickPickRow(track: Track, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.97f, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(url = track.imageUrl, modifier = Modifier.size(48.dp), radius = 6.dp)
            Spacer(Modifier.width(AppSpacing.sm))
            Column(Modifier.weight(1f)) {
                Text(track.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.size(2.dp))
                Text(track.artist, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Rounded.MoreVert, null, tint = HarmonixColors.Faint, modifier = Modifier.size(22.dp))
        }
    }
}

/** Horizontal shelf of 140dp artwork tiles. */
@Composable
private fun TrackArtShelf(tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit) {
    if (tracks.isEmpty()) return
    LazyRow(
        modifier = Modifier.height(196.dp),
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        items(tracks.size, key = { "${tracks[it].source}:${tracks[it].id}:$it" }) { i ->
            val t = tracks[i]
            PressableScale(onTap = { onPlay(tracks, i) }, pressedScale = 0.95f) {
                Column(Modifier.width(140.dp)) {
                    CoverImage(url = t.imageUrl, modifier = Modifier.size(140.dp), radius = AppRadius.sm)
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(t.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(2.dp))
                    Text(t.artist, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Shelf of collection tiles; each resolves its first track's artwork asynchronously. */
@Composable
private fun CollectionArtShelf(
    collections: List<Collection>,
    collectionRepository: CollectionRepository,
    onOpen: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.height(196.dp),
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        items(collections, key = { it.id }) { c ->
            val art by produceState<String?>(initialValue = null, c.id) {
                value = runCatching { collectionRepository.artFor(c.id) }.getOrNull()
            }
            PressableScale(onTap = { onOpen(c.id) }, pressedScale = 0.95f) {
                Column(Modifier.width(140.dp)) {
                    CoverImage(url = art, modifier = Modifier.size(140.dp), radius = AppRadius.sm)
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(c.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(2.dp))
                    Text(c.description, color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun QuickPicksSkeleton() {
    Column(Modifier.padding(horizontal = AppSpacing.md)) {
        repeat(4) {
            Row(
                modifier = Modifier.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(HarmonixColors.SurfaceHi.copy(alpha = 0.6f)))
                Spacer(Modifier.width(AppSpacing.sm))
                Box(Modifier.height(14.dp).weight(1f).clip(RoundedCornerShape(4.dp)).background(HarmonixColors.SurfaceHi.copy(alpha = 0.6f)))
            }
        }
    }
}

@Composable
private fun ShelfSkeleton() {
    LazyRow(
        modifier = Modifier.height(196.dp),
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        userScrollEnabled = false,
    ) {
        items(4) {
            Box(Modifier.size(140.dp).clip(RoundedCornerShape(AppRadius.sm)).background(HarmonixColors.SurfaceHi.copy(alpha = 0.6f)))
        }
    }
}
