package com.nandu.harmonix.ui.search

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.model.Collection
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.source.CollectionRepository
import com.nandu.harmonix.ui.components.CoverImage
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.components.TrackTile
import com.nandu.harmonix.ui.home.Async
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Search ("Discover"). Direct port of `search_screen.dart`: a floating search field, a
 * "Browse categories" grid before any query, and — once typing — an Albums shelf above a
 * ranked Songs list.
 */
@Composable
fun SearchScreen(
    onOpenCollection: (String) -> Unit,
    onOpenAlbum: (MovieAlbum) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HarmonixColors.Background),
    ) {
        SearchField(
            value = query,
            onValueChange = viewModel::setQuery,
            onClear = { viewModel.setQuery("") },
        )

        if (query.trim().isEmpty()) {
            BrowseGrid(
                collections = viewModel.collections,
                collectionRepository = viewModel.collectionRepository,
                onOpenCollection = onOpenCollection,
            )
        } else {
            SearchResults(
                query = query.trim(),
                results = results,
                albums = albums,
                onOpenAlbum = onOpenAlbum,
            )

        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AppSpacing.md)
            .clip(RoundedCornerShape(AppRadius.md))
            .background(HarmonixColors.SurfaceHi)
            .padding(horizontal = AppSpacing.sm, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(AppSpacing.xs))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    "Artists, songs, or podcasts",
                    color = HarmonixColors.Faint,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(HarmonixColors.Accent),
                textStyle = androidx.compose.material3.MaterialTheme.typography.bodyLarge.copy(
                    color = HarmonixColors.White,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            PressableScale(onTap = onClear, pressedScale = 0.9f, haptic = false) {
                Icon(Icons.Rounded.Close, "Clear", tint = HarmonixColors.Subtle, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun BrowseGrid(
    collections: List<Collection>,
    collectionRepository: CollectionRepository,
    onOpenCollection: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = AppSpacing.md, end = AppSpacing.md, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            Text(
                "Browse categories",
                color = HarmonixColors.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp),
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            )
        }
        items(collections, key = { it.id }) { c ->
            BrowseTile(collection = c, collectionRepository = collectionRepository) {
                onOpenCollection(c.id)
            }
        }
    }
}

@Composable
private fun BrowseTile(
    collection: Collection,
    collectionRepository: CollectionRepository,
    onTap: () -> Unit,
) {
    val art by produceState<String?>(initialValue = null, collection.id) {
        value = runCatching { collectionRepository.artFor(collection.id) }.getOrNull()
    }
    PressableScale(onTap = onTap, pressedScale = 0.95f) {
        Column {
            CoverImage(
                url = art,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                radius = AppRadius.sm,
            )
            Spacer(Modifier.height(AppSpacing.xs))
            Text(
                collection.title,
                color = HarmonixColors.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                collection.description,
                color = HarmonixColors.Subtle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SearchResults(
    query: String,
    results: Async<List<com.nandu.harmonix.data.model.Track>>,
    albums: Async<List<MovieAlbum>>,
    onOpenAlbum: (MovieAlbum) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // Albums shelf (only when present).
        val albumList = (albums as? Async.Data)?.value.orEmpty()
        if (albumList.isNotEmpty()) {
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
        }

        // Songs.
        when (results) {
            is Async.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HarmonixColors.Accent)
                }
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
                        TrackTile(track = tracks[i], queue = tracks, index = i)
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
