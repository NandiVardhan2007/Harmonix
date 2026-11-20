package com.nandu.harmonix.ui.search

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.nandu.harmonix.ui.theme.LiquidGlassPreset
import com.nandu.harmonix.ui.theme.LocalLiquidGlass
import com.nandu.harmonix.ui.theme.liquidGlassChrome
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Collection
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.OnlinePlaylist
import com.nandu.harmonix.data.model.PodcastShow
import com.nandu.harmonix.data.source.CollectionRepository
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.topFadingEdge
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.home.Async
import com.nandu.harmonix.ui.player.PlayerViewModel
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/**
 * Search ("Discover"). Direct port of `search_screen.dart`: a floating search field, a
 * "Browse categories" grid before any query, and — once typing — an Albums shelf above a
 * ranked Songs list.
 */
@Composable
fun SearchScreen(
    onOpenCollection: (String) -> Unit,
    onOpenAlbum: (MovieAlbum) -> Unit,
    onOpenOnlinePlaylist: (String) -> Unit = {},
    onOpenPodcastShow: (String, String) -> Unit = { _, _ -> },
    deepLinkManager: com.nandu.harmonix.ui.navigation.DeepLinkManager? = null,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
    player: PlayerViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val isUrlQuery by viewModel.isUrlQuery.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val podcasts by viewModel.podcasts.collectAsStateWithLifecycle()
    val recents by viewModel.recentSearches.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // Voice search: fire the system speech recognizer and feed the top result straight into a
    // committed search. Gracefully no-ops if no recognizer is installed (rare, but possible).
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) viewModel.commitSearch(spoken)
        }
    }
    val onVoice: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a song, artist, or album")
        }
        runCatching { voiceLauncher.launch(intent) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background),
    ) {
        SearchField(
            value = query,
            onValueChange = viewModel::setQuery,
            onClear = { viewModel.setQuery("") },
            onSubmit = {
                if (isUrlQuery) {
                    deepLinkManager?.handleUrl(query)
                } else {
                    viewModel.commitSearch(query)
                }
            },
            onVoice = onVoice,
        )

        if (isUrlQuery) {
            LinkDetectionCard(
                url = query,
                onResolve = { deepLinkManager?.handleUrl(query) },
            )
        }

        val q = query.trim()
        when {
            // Before typing: recent searches (if any) + browse grid.
            q.isEmpty() -> BrowseGrid(
                collections = viewModel.collections,
                collectionRepository = viewModel.collectionRepository,
                onOpenCollection = onOpenCollection,
                recents = recents,
                onRecentTap = { viewModel.commitSearch(it) },
                onRecentRemove = { viewModel.removeRecent(it) },
                onClearRecents = { viewModel.clearRecents() },
            )
            // Typing but suggestions available and no committed result yet: show suggestions.
            else -> {
                SearchFilterChips(selected = filter, onSelect = viewModel::setFilter)
                SearchResults(
                    query = q,
                    results = results,
                    albums = albums,
                    playlists = playlists,
                    podcasts = podcasts,
                    filter = filter,
                    suggestions = suggestions,
                    onOpenAlbum = onOpenAlbum,
                    onSuggestionTap = { viewModel.commitSearch(it) },
                    onPlayPlaylist = { pl -> onOpenOnlinePlaylist(pl.id) },
                    onPlayPodcast = { pod -> onOpenPodcastShow(pod.id, pod.title) },
                )
            }
        }
    }
}

@Composable
private fun SearchFilterChips(selected: SearchFilter, onSelect: (SearchFilter) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        items(SearchFilter.entries.size) { i ->
            val f = SearchFilter.entries[i]
            val active = f == selected
            val bg by androidx.compose.animation.animateColorAsState(
                if (active) HarmonixColors.Accent else HarmonixColors.Gray15,
                label = "searchChipBg",
            )
            val scale by androidx.compose.animation.core.animateFloatAsState(if (active) 1.05f else 1f, label = "searchChipScale")
            Box(
                modifier = Modifier
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clip(RoundedCornerShape(AppRadius.full))
                    .background(bg)
                    .clickable { onSelect(f) }
                    .padding(horizontal = AppSpacing.md, vertical = 7.dp),
            ) {
                Text(
                    f.name.lowercase().replaceFirstChar { it.uppercase() },
                    color = if (active) Color.Black else HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun LinkDetectionCard(
    url: String,
    onResolve: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
            .clip(RoundedCornerShape(AppRadius.md))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        HarmonixColors.Accent.copy(alpha = 0.22f),
                        HarmonixColors.Gray20,
                    )
                )
            )
            .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(AppRadius.md))
            .clickable(onClick = onResolve)
            .padding(AppSpacing.md),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(HarmonixColors.Accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = HarmonixColors.White,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Shared Music Link Detected",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Tap to resolve & stream in studio 320kbps audio",
                    color = HarmonixColors.Subtle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    onVoice: () -> Unit,
) {
    val glass = LocalLiquidGlass.current
    val shape = RoundedCornerShape(AppRadius.md)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AppSpacing.md)
            .clip(shape)
            .then(
                if (glass) Modifier.liquidGlassChrome(shape, glass, LiquidGlassPreset.Card)
                else Modifier
            )
            .background(if (glass) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.75f) else HarmonixColors.Gray15)
            .padding(horizontal = AppSpacing.sm, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = HarmonixColors.Gray70, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(AppSpacing.xs))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    "What do you want to listen to?",
                    color = HarmonixColors.Gray70,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(HarmonixColors.Accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSubmit() }),
                textStyle = androidx.compose.material3.MaterialTheme.typography.bodyLarge.copy(
                    color = HarmonixColors.White,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            PressableScale(onTap = onClear, pressedScale = 0.9f, haptic = false) {
                Icon(Icons.Rounded.Close, "Clear", tint = HarmonixColors.Gray70, modifier = Modifier.size(20.dp))
            }
        } else {
            PressableScale(onTap = onVoice, pressedScale = 0.9f) {
                Icon(Icons.Rounded.Mic, "Voice search", tint = HarmonixColors.Gray70, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BrowseGrid(
    collections: List<Collection>,
    collectionRepository: CollectionRepository,
    onOpenCollection: (String) -> Unit,
    recents: List<String>,
    onRecentTap: (String) -> Unit,
    onRecentRemove: (String) -> Unit,
    onClearRecents: () -> Unit,
) {
    LazyVerticalGrid(
        modifier = Modifier.topFadingEdge(),
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = AppSpacing.md, end = AppSpacing.md, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        // Recent searches (chips), only if any exist.
        if (recents.isNotEmpty()) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Recent searches",
                            color = HarmonixColors.White,
                            fontWeight = FontWeight.Bold,
                            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                        )
                        PressableScale(onTap = onClearRecents, pressedScale = 0.9f, haptic = false) {
                            Text("Clear", color = HarmonixColors.Gray70, fontWeight = FontWeight.SemiBold, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.xs))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        recents.forEach { r ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppRadius.full))
                                    .background(HarmonixColors.Gray15)
                                    .clickable { onRecentTap(r) }
                                    .padding(start = AppSpacing.sm, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.History, null, tint = HarmonixColors.Gray70, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(r, color = HarmonixColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.width(4.dp))
                                PressableScale(onTap = { onRecentRemove(r) }, pressedScale = 0.85f, haptic = false) {
                                    Icon(Icons.Rounded.Close, "Remove", tint = HarmonixColors.Gray50, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(AppSpacing.sm))
                }
            }
        }
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            Text(
                "Browse all",
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp),
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            )
        }
        itemsIndexed(collections, key = { _, it -> it.id }) { index, c ->
            BrowseTile(
                collection = c,
                collectionRepository = collectionRepository,
                index = index,
            ) {
                onOpenCollection(c.id)
            }
        }
    }
}

private val CategoryColors = listOf(
    HarmonixColors.EncoreOrange,
    HarmonixColors.EncoreAzure,
    HarmonixColors.EncoreElectricSeafoam,
    HarmonixColors.EncoreSalmon,
    HarmonixColors.EncorePurple,
    HarmonixColors.EncoreRed,
    HarmonixColors.EncoreLavender,
    HarmonixColors.EncoreWarmYellow,
    HarmonixColors.EncoreHotPink,
    HarmonixColors.EncoreDeepGreen,
    HarmonixColors.EncoreBrown,
)

/**
 * Spotify Encore Category Card.
 * Solid genre color tile with bold title at top-left and rotated 24-degree artwork
 * half-clipped in the bottom-right corner.
 */
@Composable
private fun BrowseTile(
    collection: Collection,
    collectionRepository: CollectionRepository,
    index: Int,
    onTap: () -> Unit,
) {
    val art by produceState<String?>(initialValue = null, collection.id) {
        value = runCatching { collectionRepository.artFor(collection.id) }.getOrNull()
    }
    val cardColor = remember(collection.id, index) {
        CategoryColors[index % CategoryColors.size]
    }

    PressableScale(onTap = onTap, pressedScale = 0.96f) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(AppRadius.card))
                .background(cardColor),
        ) {
            // Tilted 24-degree artwork half-clipped in the bottom-right corner (Spotify signature)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .graphicsLayer {
                        rotationZ = 24f
                        translationX = 14.dp.toPx()
                        translationY = 8.dp.toPx()
                    }
                    .size(68.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(HarmonixColors.Gray20),
            ) {
                CoverImage(
                    url = art,
                    modifier = Modifier.fillMaxSize(),
                    radius = 4.dp,
                )
            }

            // Bold white category title at top-left
            Text(
                text = collection.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .padding(start = 12.dp, top = 12.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun SearchResults(
    query: String,
    results: Async<List<com.nandu.harmonix.data.model.Track>>,
    albums: Async<List<MovieAlbum>>,
    playlists: Async<List<OnlinePlaylist>>,
    podcasts: Async<List<PodcastShow>>,
    filter: SearchFilter,
    suggestions: List<String>,
    onOpenAlbum: (MovieAlbum) -> Unit,
    onSuggestionTap: (String) -> Unit,
    onPlayPlaylist: (OnlinePlaylist) -> Unit,
    onPlayPodcast: (PodcastShow) -> Unit,
) {
    val showAlbums = filter == SearchFilter.ALL || filter == SearchFilter.ALBUMS
    val showPlaylists = filter == SearchFilter.ALL || filter == SearchFilter.PLAYLISTS
    val showPodcasts = filter == SearchFilter.ALL || filter == SearchFilter.PODCASTS
    val showSongs = filter == SearchFilter.ALL || filter == SearchFilter.SONGS

    LazyColumn(
        modifier = Modifier.fillMaxSize().topFadingEdge(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // Query-completion suggestions (only while results are still loading/typing).
        val filteredSuggestions = suggestions.filterNot { it.equals(query, ignoreCase = true) }
        if (filteredSuggestions.isNotEmpty() && results is Async.Loading) {
            items(filteredSuggestions.size, key = { "sug:${filteredSuggestions[it]}" }) { i ->
                val s = filteredSuggestions[i]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSuggestionTap(s) }
                        .padding(horizontal = AppSpacing.md, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text(s, color = HarmonixColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Albums shelf (only when present + filter allows).
        val albumList = (albums as? Async.Data)?.value.orEmpty()
        if (showAlbums && albumList.isNotEmpty()) {
            item {
                Text(
                    "Albums",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
            }
            item {
                LazyRow(
                    modifier = Modifier.height(180.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    items(albumList, key = { it.id }) { album ->
                        AlbumTile(album = album) { onOpenAlbum(album) }
                    }
                }
            }
        } else if (filter == SearchFilter.ALBUMS && albums is Async.Loading) {
            item { com.nandu.harmonix.ui.components.TrackListSkeleton(count = 6) }
        } else if (filter == SearchFilter.ALBUMS && albums is Async.Data && albumList.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), contentAlignment = Alignment.Center) {
                    Text("No albums found for \"$query\"", color = HarmonixColors.Subtle)
                }
            }
        }

        // Playlists shelf / list.
        val playlistList = (playlists as? Async.Data)?.value.orEmpty()
        if (showPlaylists && playlistList.isNotEmpty()) {
            item {
                Text(
                    "Playlists",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
            }
            if (filter == SearchFilter.PLAYLISTS) {
                items(playlistList, key = { "pl_${it.id}" }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayPlaylist(pl) }
                            .padding(horizontal = AppSpacing.md, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(url = pl.imageUrl, modifier = Modifier.size(56.dp), radius = 6.dp)
                        Spacer(Modifier.width(AppSpacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text(pl.title, color = HarmonixColors.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
                            Text(pl.subtitle ?: "Playlist • ${pl.songCount} songs", color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                item {
                    LazyRow(
                        modifier = Modifier.height(180.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        items(playlistList, key = { it.id }) { pl ->
                            OnlinePlaylistTile(playlist = pl) { onPlayPlaylist(pl) }
                        }
                    }
                }
            }
        } else if (filter == SearchFilter.PLAYLISTS && playlists is Async.Loading) {
            item { com.nandu.harmonix.ui.components.TrackListSkeleton(count = 6) }
        } else if (filter == SearchFilter.PLAYLISTS && playlists is Async.Data && playlistList.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), contentAlignment = Alignment.Center) {
                    Text("No playlists found for \"$query\"", color = HarmonixColors.Subtle)
                }
            }
        }

        // Podcasts & Shows shelf / list.
        val podcastList = (podcasts as? Async.Data)?.value.orEmpty()
        if (showPodcasts && podcastList.isNotEmpty()) {
            item {
                Text(
                    "Podcasts & Shows",
                    color = HarmonixColors.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
            }
            if (filter == SearchFilter.PODCASTS) {
                items(podcastList, key = { "pod_${it.id}" }) { pod ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayPodcast(pod) }
                            .padding(horizontal = AppSpacing.md, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(url = pod.imageUrl, modifier = Modifier.size(56.dp), radius = 8.dp)
                        Spacer(Modifier.width(AppSpacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text(pod.title, color = HarmonixColors.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
                            Text(pod.publisher ?: "Show • Season ${pod.seasonNumber}", color = HarmonixColors.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                item {
                    LazyRow(
                        modifier = Modifier.height(180.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        items(podcastList, key = { it.id }) { pod ->
                            PodcastTile(podcast = pod) { onPlayPodcast(pod) }
                        }
                    }
                }
            }
        } else if (filter == SearchFilter.PODCASTS && podcasts is Async.Loading) {
            item { com.nandu.harmonix.ui.components.TrackListSkeleton(count = 6) }
        } else if (filter == SearchFilter.PODCASTS && podcasts is Async.Data && podcastList.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), contentAlignment = Alignment.Center) {
                    Text("No podcasts found for \"$query\"", color = HarmonixColors.Subtle)
                }
            }
        }

        // Songs.
        if (showSongs) {
            when (results) {
                is Async.Loading -> item {
                    com.nandu.harmonix.ui.components.TrackListSkeleton(count = 8)
                }
                is Async.Error -> item {
                    Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), contentAlignment = Alignment.Center) {
                        Text("Error: ${results.message}", color = HarmonixColors.Subtle)
                    }
                }
                is Async.Data -> {
                    val tracks = results.value
                    if (tracks.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), contentAlignment = Alignment.Center) {
                                Text("No songs found for \"$query\"", color = HarmonixColors.Subtle)
                            }
                        }
                    } else {
                        item {
                            Text(
                                "Songs",
                                color = HarmonixColors.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                            )
                        }
                        items(tracks.size, key = { "${tracks[it].source}:${tracks[it].id}:$it" }) { i ->
                            TrackTile(track = tracks[i], queue = tracks, index = i, modifier = Modifier.animateItem())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumTile(album: MovieAlbum, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.94f) {
        Column(Modifier.width(130.dp).padding(horizontal = 4.dp)) {
            CoverImage(url = album.imageUrl, modifier = Modifier.size(130.dp), radius = 12.dp)
            Spacer(Modifier.height(AppSpacing.xs))
            Text(
                album.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
            Text(
                album.subtitle,
                color = HarmonixColors.Subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun OnlinePlaylistTile(playlist: OnlinePlaylist, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.94f) {
        Column(Modifier.width(130.dp).padding(horizontal = 4.dp)) {
            CoverImage(url = playlist.imageUrl, modifier = Modifier.size(130.dp), radius = 8.dp)
            Spacer(Modifier.height(AppSpacing.xs))
            Text(
                playlist.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
            Text(
                playlist.subtitle ?: "${playlist.songCount} songs",
                color = HarmonixColors.Subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PodcastTile(podcast: PodcastShow, onTap: () -> Unit) {
    PressableScale(onTap = onTap, pressedScale = 0.94f) {
        Column(Modifier.width(130.dp).padding(horizontal = 4.dp)) {
            CoverImage(url = podcast.imageUrl, modifier = Modifier.size(130.dp), radius = 10.dp)
            Spacer(Modifier.height(AppSpacing.xs))
            Text(
                podcast.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
            Text(
                podcast.publisher ?: "Show • Season ${podcast.seasonNumber}",
                color = HarmonixColors.Subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
        }
    }
}
