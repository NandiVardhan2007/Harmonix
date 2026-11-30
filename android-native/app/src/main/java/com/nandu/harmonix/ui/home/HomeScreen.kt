package com.nandu.harmonix.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.nandu.harmonix.ui.theme.LiquidGlassPreset
import com.nandu.harmonix.ui.theme.LocalLiquidGlass
import com.nandu.harmonix.ui.theme.liquidGlassChrome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Collection
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.CollectionRepository
import com.nandu.harmonix.data.source.DailyMix
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.LocalReducedMotion
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.topFadingEdge
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.components.shimmer
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import com.nandu.harmonix.ui.theme.SpotifyType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.nandu.harmonix.data.model.OnlinePlaylist
import com.nandu.harmonix.data.model.PodcastShow
import kotlin.math.ceil
import kotlin.math.min
import kotlinx.coroutines.delay

/**
 * Home ("Listen"). Direct port of `home_screen.dart`: a quiet monochrome greeting header,
 * the YTM mood-chip row, a paging "Quick picks" grid, "Trending now" + "Made for you"
 * artwork shelves, and "The countdown" full list. Artwork carries all the colour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenCollection: (String) -> Unit,
    onOpenOnlinePlaylist: (String) -> Unit = {},
    onOpenPodcastShow: (String, String) -> Unit = { _, _ -> },
    onOpenFmRadio: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenDonate: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
) {
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val trending by viewModel.trending.collectAsStateWithLifecycle()
    val newReleases by viewModel.newReleases.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val onRepeat by viewModel.onRepeat.collectAsStateWithLifecycle()
    val dailyMixes by viewModel.dailyMixes.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val refreshKey by viewModel.refreshKey.collectAsStateWithLifecycle()
    val shelfCollections = viewModel.madeForYou.ifEmpty { viewModel.collections }

    val tabFilter by viewModel.tabFilter.collectAsStateWithLifecycle()
    val featuredPlaylists by viewModel.featuredPlaylists.collectAsStateWithLifecycle()
    val featuredPodcasts by viewModel.featuredPodcasts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // Spotify 6-item Shortcuts Grid (HomeShortcutsSectionView from decompiled app)
    val shortcutTracks = remember(recentlyPlayed, newReleases, trending, refreshKey) {
        if (recentlyPlayed.isNotEmpty() && refreshKey == 0L) {
            recentlyPlayed.take(6)
        } else {
            val nr = (newReleases as? Async.Data)?.value.orEmpty()
            val tr = (trending as? Async.Data)?.value.orEmpty()
            val seed = if (refreshKey != 0L) (refreshKey % 10).toInt() else 0
            val nrShifted = if (nr.isNotEmpty()) nr.drop(seed % nr.size) + nr.take(seed % nr.size) else emptyList()
            val trShifted = if (tr.isNotEmpty()) tr.drop(seed % tr.size) + tr.take(seed % tr.size) else emptyList()
            if (nrShifted.isNotEmpty() && trShifted.isNotEmpty()) {
                (nrShifted.take(3) + trShifted.take(3))
            } else {
                nrShifted.take(6).ifEmpty { trShifted.take(6) }.ifEmpty { recentlyPlayed.take(6) }
            }
        }
    }

    // Quick picks: dynamic diverse mix curated from new releases and trending, non-identical to Trending Now
    val quickPickTracks = remember(newReleases, trending, refreshKey) {
        val nr = (newReleases as? Async.Data)?.value.orEmpty()
        val tr = (trending as? Async.Data)?.value.orEmpty()
        val list = ArrayList<Track>()
        val seen = HashSet<String>()
        val seed = if (refreshKey != 0L) (refreshKey % 12).toInt() else 0
        val nrRotated = if (nr.isNotEmpty()) nr.drop(seed % nr.size) + nr.take(seed % nr.size) else emptyList()
        val trOffset = if (tr.isNotEmpty()) {
            val dropCount = (6 + seed) % tr.size
            tr.drop(dropCount) + tr.take(dropCount)
        } else emptyList()
        val maxLen = maxOf(nrRotated.size, trOffset.size)
        for (i in 0 until maxLen) {
            if (i < nrRotated.size && seen.add(nrRotated[i].id)) list.add(nrRotated[i])
            if (i < trOffset.size && seen.add(trOffset[i].id)) list.add(trOffset[i])
        }
        if (list.size >= 6) list.take(12) else (nr + tr).distinctBy { it.id }.take(12)
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { viewModel.refresh() },
        modifier = modifier.fillMaxWidth().background(HarmonixColors.Background),
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .background(HarmonixColors.Background)
            .topFadingEdge(),
        contentPadding = PaddingValues(top = AppSpacing.xs, bottom = 24.dp),
    ) {
        // Greeting header with direct shortcuts to FM Radio, Listening Stats/Wrapped, and Support.
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = greeting(userName),
                    modifier = Modifier.weight(1f),
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                )
                IconButton(onClick = onOpenFmRadio, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = "FM Radio (Offline)",
                        tint = HarmonixColors.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(2.dp))
                IconButton(onClick = onOpenStats, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Harmonix Wrapped & Stats",
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(2.dp))
                IconButton(onClick = onOpenDonate, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.LocalCafe,
                        contentDescription = "Support via UPI",
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Spotify top category pills (All | Music | Podcasts).
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppSpacing.md, end = AppSpacing.md, top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HomePill("All", tabFilter == HomeTabFilter.ALL) { viewModel.setTabFilter(HomeTabFilter.ALL) }
                HomePill("Music", tabFilter == HomeTabFilter.MUSIC) { viewModel.setTabFilter(HomeTabFilter.MUSIC) }
                HomePill("Podcasts", tabFilter == HomeTabFilter.PODCASTS) { viewModel.setTabFilter(HomeTabFilter.PODCASTS) }
            }
        }

        if (tabFilter == HomeTabFilter.PODCASTS) {
            item { Spacer(Modifier.height(AppSpacing.sm)) }
            if (featuredPodcasts.isNotEmpty()) {
                val firstShelf = if (featuredPodcasts.size > 8) featuredPodcasts.take(8) else featuredPodcasts
                val secondShelf = if (featuredPodcasts.size > 8) featuredPodcasts.drop(8).take(8) else emptyList()
                val thirdShelf = if (featuredPodcasts.size > 16) featuredPodcasts.drop(16) else emptyList()

                item { ShelfHeader("Popular podcasts & talk shows") }
                item { Spacer(Modifier.height(AppSpacing.md)) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = AppSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(firstShelf, key = { it.id }) { pod ->
                            PodcastCard(show = pod) { onOpenPodcastShow(pod.id, pod.title) }
                        }
                    }
                }
                item { Spacer(Modifier.height(AppSpacing.xl)) }

                if (secondShelf.isNotEmpty()) {
                    item { ShelfHeader("Stories & Audio Shows") }
                    item { Spacer(Modifier.height(AppSpacing.md)) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.md),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(secondShelf, key = { it.id }) { pod ->
                                PodcastCard(show = pod) { onOpenPodcastShow(pod.id, pod.title) }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(AppSpacing.xl)) }
                }

                if (thirdShelf.isNotEmpty()) {
                    item { ShelfHeader("More Shows & Episodes") }
                    item { Spacer(Modifier.height(AppSpacing.md)) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.md),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(thirdShelf, key = { it.id }) { pod ->
                                PodcastCard(show = pod) { onOpenPodcastShow(pod.id, pod.title) }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(AppSpacing.xl)) }
                }
            } else {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.xl),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = HarmonixColors.Accent)
                    }
                }
            }
        } else {
            // Mood / genre chips (Music & All).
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

            item { Spacer(Modifier.height(AppSpacing.md)) }

            if (shortcutTracks.isNotEmpty()) {
                item {
                    ShortcutsGrid(
                        tracks = shortcutTracks,
                        onPlay = { list, i -> player.playQueue(list, i) },
                    )
                }
                item { Spacer(Modifier.height(AppSpacing.xl)) }
            }

            // Featured playlists shelf.
            if (featuredPlaylists.isNotEmpty()) {
                item { ShelfHeader("Featured playlists & charts") }
                item { Spacer(Modifier.height(AppSpacing.md)) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = AppSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(featuredPlaylists, key = { it.id }) { pl ->
                            PlaylistCard(playlist = pl) { onOpenOnlinePlaylist(pl.id) }
                        }
                    }
                }
                item { Spacer(Modifier.height(AppSpacing.xl)) }
            }

            // Podcasts shelf on ALL tab.
            if (tabFilter == HomeTabFilter.ALL && featuredPodcasts.isNotEmpty()) {
                item { ShelfHeader("Podcasts & shows") }
                item { Spacer(Modifier.height(AppSpacing.md)) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = AppSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(featuredPodcasts, key = { it.id }) { pod ->
                            PodcastCard(show = pod) { onOpenPodcastShow(pod.id, pod.title) }
                        }
                    }
                }
                item { Spacer(Modifier.height(AppSpacing.xl)) }
            }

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

        // On Repeat — songs the user keeps replaying (on-device, from play stats).
        if (onRepeat.isNotEmpty()) {
            item { ShelfHeader("On Repeat") }
            item { Spacer(Modifier.height(AppSpacing.md)) }
            item {
                TrackArtShelf(
                    tracks = onRepeat,
                    onPlay = { list, i -> player.playQueue(list, i) },
                )
            }
            item { Spacer(Modifier.height(AppSpacing.xl)) }
        }

        // Daily mixes — personalised, generated on-device from listening history.
        if (dailyMixes.isNotEmpty()) {
            item { ShelfHeader("Made for you") }
            item { Spacer(Modifier.height(AppSpacing.md)) }
            item {
                DailyMixShelf(
                    mixes = dailyMixes,
                    onOpen = { mix -> onOpenOnlinePlaylist(mix.id) },
                )
            }
            item { Spacer(Modifier.height(AppSpacing.xl)) }
        }

        // Quick picks: diverse dynamic mixed tracks.
        item { ShelfHeader("Quick picks") }
        item { Spacer(Modifier.height(AppSpacing.sm)) }
        item {
            if (quickPickTracks.isNotEmpty()) {
                QuickPicksPager(
                    tracks = quickPickTracks,
                    onPlay = { list, i -> player.playQueue(list, i) },
                )
            } else when (trending) {
                is Async.Loading -> QuickPicksSkeleton()
                is Async.Error -> ShelfError(message = (trending as Async.Error).message, onRetry = { viewModel.loadTrending() })
                else -> QuickPicksSkeleton()
            }
        }

        item { Spacer(Modifier.height(AppSpacing.xl)) }

        // Fresh hits & new releases shelf (live from JioSaavn newest releases).
        when (val nr = newReleases) {
            is Async.Data -> if (nr.value.isNotEmpty()) {
                item { ShelfHeader("Fresh hits & new releases") }
                item { Spacer(Modifier.height(AppSpacing.md)) }
                item {
                    TrackArtShelf(
                        tracks = nr.value.take(12),
                        onPlay = { list, i -> player.playQueue(list, i) },
                    )
                }
                item { Spacer(Modifier.height(AppSpacing.xl)) }
            }
            is Async.Loading -> {
                item { ShelfHeader("Fresh hits & new releases") }
                item { Spacer(Modifier.height(AppSpacing.md)) }
                item { ShelfSkeleton() }
                item { Spacer(Modifier.height(AppSpacing.xl)) }
            }
            is Async.Error -> {}
        }

        // Trending now shelf (Official Superhits & Top Charts).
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

        // Curated collections shelf.
        item { ShelfHeader("Discover") }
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

/**
 * Fades + lifts its content in on first composition, delayed by `index * 35ms` so a shelf's
 * tiles cascade in rather than snapping as a block. Reduced-motion shows content instantly.
 */
@Composable
private fun StaggeredEntrance(index: Int, content: @Composable () -> Unit) {
    val reducedMotion = LocalReducedMotion.current
    var visible by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            delay(index * 35L)
            visible = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "shelfStagger",
    )
    Box(
        Modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 24.dp.toPx()
        },
    ) {
        content()
    }
}

@Composable
private fun ShelfHeader(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(horizontal = AppSpacing.md),
        color = HarmonixColors.White,
        fontWeight = FontWeight.Bold,
        style = SpotifyType.DisplayTitle2.copy(fontSize = 22.sp),
    )
}

/**
 * Spotify 6-item Shortcuts Grid (`HomeShortcutsSectionView.java` in decompiled Spotify app).
 * 2-column grid of 56dp tall quick-launch shortcut cards.
 */
@Composable
private fun ShortcutsGrid(
    tracks: List<Track>,
    onPlay: (List<Track>, Int) -> Unit,
) {
    val items = tracks.take(6)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { track ->
                    val idx = tracks.indexOf(track)
                    ShortcutCard(
                        track = track,
                        onClick = { onPlay(tracks, idx) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ShortcutCard(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(8.dp)
    PressableScale(onTap = onClick, pressedScale = 0.96f, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(shape)
                .then(
                    if (glass) Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.Card)
                    else Modifier
                )
                .background(if (glass) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.70f) else HarmonixColors.Gray15),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(
                url = track.imageUrl,
                modifier = Modifier.size(56.dp),
                radius = 0.dp,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = track.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
        }
    }
}

@Composable
private fun MoodChip(title: String, onTap: () -> Unit) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(AppRadius.full)
    PressableScale(onTap = onTap, pressedScale = 0.94f) {
        Box(
            modifier = Modifier
                .height(38.dp)
                .clip(shape)
                .then(
                    if (glass) Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.Button)
                    else Modifier
                )
                .background(if (glass) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f) else HarmonixColors.SurfaceHi)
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

/** Shelf of personalised daily-mix tiles; tapping opens the full playlist. */
@Composable
private fun DailyMixShelf(mixes: List<DailyMix>, onOpen: (DailyMix) -> Unit) {
    if (mixes.isEmpty()) return
    LazyRow(
        modifier = Modifier.height(210.dp),
        contentPadding = PaddingValues(horizontal = AppSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        items(mixes.size, key = { mixes[it].id }) { i ->
            val mix = mixes[i]
            StaggeredEntrance(index = i) {
                PressableScale(onTap = { onOpen(mix) }, pressedScale = 0.95f) {
                    Column(Modifier.width(140.dp)) {
                        CoverImage(url = mix.coverUrl, modifier = Modifier.size(140.dp), radius = AppRadius.sm)
                        Spacer(Modifier.height(AppSpacing.xs))
                        Text(mix.title, color = HarmonixColors.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.size(2.dp))
                        Text(mix.subtitle, color = HarmonixColors.Subtle, maxLines = 2, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    }
                }
            }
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
            StaggeredEntrance(index = i) {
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
            val idx = collections.indexOfFirst { it.id == c.id }.coerceAtLeast(0)
            StaggeredEntrance(index = idx) {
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
}

@Composable
private fun QuickPicksSkeleton() {
    Column(Modifier.padding(horizontal = AppSpacing.md)) {
        repeat(4) {
            Row(
                modifier = Modifier.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).shimmer())
                Spacer(Modifier.width(AppSpacing.sm))
                Box(Modifier.height(14.dp).weight(1f).clip(RoundedCornerShape(4.dp)).shimmer())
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
            Box(Modifier.size(140.dp).clip(RoundedCornerShape(AppRadius.sm)).shimmer())
        }
    }
}

/** Spotify category pill filter for the Home top bar. */
@Composable
private fun HomePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(AppRadius.full)
    PressableScale(onTap = onClick, haptic = false) {
        Box(
            modifier = Modifier
                .clip(shape)
                .then(
                    if (glass && !selected) Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.Button)
                    else Modifier
                )
                .background(
                    if (selected) HarmonixColors.Accent
                    else if (glass) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.60f)
                    else HarmonixColors.Gray20
                )
                .padding(horizontal = 16.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) HarmonixColors.OnAccent else HarmonixColors.White,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
            )
        }
    }
}

/** Spotify-style square card for online playlists. */
@Composable
private fun PlaylistCard(playlist: OnlinePlaylist, onClick: () -> Unit) {
    PressableScale(onTap = onClick, pressedScale = 0.94f) {
        Column(Modifier.width(140.dp)) {
            CoverImage(
                url = playlist.imageUrl,
                modifier = Modifier.size(140.dp),
                radius = 6.dp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                playlist.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                playlist.subtitle ?: "${playlist.songCount} songs",
                color = HarmonixColors.Gray70,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Spotify-style podcast and show card. */
@Composable
private fun PodcastCard(show: PodcastShow, onClick: () -> Unit) {
    PressableScale(onTap = onClick, pressedScale = 0.94f) {
        Column(Modifier.width(140.dp)) {
            CoverImage(
                url = show.imageUrl,
                modifier = Modifier.size(140.dp),
                radius = 8.dp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                show.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                show.publisher ?: "Show • Season ${show.seasonNumber}",
                color = HarmonixColors.Gray70,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

