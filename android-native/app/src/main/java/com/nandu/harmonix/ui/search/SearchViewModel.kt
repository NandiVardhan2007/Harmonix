package com.nandu.harmonix.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.Collection
import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.MusicCollections
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.CollectionRepository
import com.nandu.harmonix.data.source.MusicRepository
import com.nandu.harmonix.data.source.SaavnSource
import com.nandu.harmonix.data.source.SearchHistoryRepository
import com.nandu.harmonix.ui.home.Async
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import com.nandu.harmonix.data.model.OnlinePlaylist
import com.nandu.harmonix.data.model.PodcastShow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Search result category filter shown as chips above the results (Spotify standard). */
enum class SearchFilter { ALL, SONGS, PLAYLISTS, ALBUMS, PODCASTS }

/**
 * Search screen state. Ports `search_screen.dart` + `search_provider.dart`
 * (`queryProvider`, `searchProvider`, `albumSearchProvider`).
 *
 * The Flutter app fired a fresh search on every keystroke and leaned on a per-query
 * cache to avoid duplicate network. Here the query is debounced (220ms) and the newest
 * query wins via [flatMapLatest] — same visible result set, without hammering the network
 * on each character. Empty query resolves immediately so the browse grid shows at once.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: MusicRepository,
    val saavn: SaavnSource,
    val collectionRepository: CollectionRepository,
    private val searchHistory: SearchHistoryRepository,
) : ViewModel() {

    /** Curated set for the pre-query browse grid. */
    val collections: List<Collection> = MusicCollections.all

    /** Recent submitted queries (chips shown before typing). */
    val recentSearches: StateFlow<List<String>> = searchHistory.recents

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    fun setFilter(value: SearchFilter) { _filter.value = value }

    fun setQuery(value: String) {
        _query.value = value
    }

    /** True when query contains a music streaming or deep URL. */
    val isUrlQuery: StateFlow<Boolean> = _query
        .map { isMusicUrl(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    companion object {
        fun isMusicUrl(input: String): Boolean {
            val t = input.trim().lowercase()
            return t.startsWith("http://") || t.startsWith("https://") || t.startsWith("harmonix://") ||
                t.contains("spotify.com") || t.contains("spotify.link") ||
                t.contains("youtube.com") || t.contains("youtu.be") ||
                t.contains("jiosaavn.com")
        }
    }

    /** Persist a query to recents — call when the user commits (submits / taps a suggestion). */
    fun commitSearch(value: String) {
        val q = value.trim()
        if (q.isEmpty()) return
        _query.value = q
        searchHistory.push(q)
    }

    fun removeRecent(query: String) = searchHistory.remove(query)
    fun clearRecents() = searchHistory.clear()

    private val debouncedQuery = _query
        .map { it.trim() }
        .distinctUntilChanged()
        .debounce { if (it.isEmpty()) 0L else 220L }

    /** Live query-completion suggestions from JioSaavn autocomplete (debounced, newest wins). */
    val suggestions: StateFlow<List<String>> = debouncedQuery
        .flatMapLatest { q ->
            if (q.length < 2) flowOf(emptyList())
            else flow { emit(runCatching { saavn.suggest(q) }.getOrDefault(emptyList())) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Ranked, merged song results across all three sources. Two-phase for speed: results
     * appear the instant the network returns (no artwork wait), then a second emission
     * fills in corrected album covers for YouTube tracks in the background.
     */
    val results: StateFlow<Async<List<Track>>> = debouncedQuery
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flowOf(Async.Data(emptyList()))
            } else {
                flow {
                    emit(Async.Loading)
                    // Low-Latency Phase 1: Emit fast Saavn results immediately (<250ms)
                    val fastSaavn = runCatching { saavn.search(q, 25) }.getOrDefault(emptyList())
                    if (fastSaavn.isNotEmpty()) {
                        emit(Async.Data(fastSaavn))
                    }
                    // Phase 2: Full multi-source aggregated & ranked search
                    val base = runCatching { repository.search(q, enrich = false) }
                    base.fold(
                        onSuccess = { list ->
                            if (list.isNotEmpty() && list != fastSaavn) {
                                emit(Async.Data(list))
                            } else if (fastSaavn.isEmpty()) {
                                emit(Async.Data(list))
                            }
                            // Phase 3: Corrected covers for YouTube tracks
                            val enriched = runCatching { repository.enrichArtwork(list) }.getOrDefault(list)
                            if (enriched !== list && enriched != list) emit(Async.Data(enriched))
                        },
                        onFailure = {
                            if (fastSaavn.isEmpty()) emit(Async.Error(it.message ?: "Search failed"))
                        },
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Async.Data(emptyList()))

    /** JioSaavn movie-album results (independent of songs, matches `albumSearchProvider`). */
    val albums: StateFlow<Async<List<MovieAlbum>>> = debouncedQuery
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flowOf(Async.Data(emptyList()))
            } else {
                flow {
                    emit(Async.Loading)
                    val r = runCatching { saavn.searchAlbums(q, 12) }
                    emit(r.fold(
                        onSuccess = { Async.Data(it) },
                        onFailure = { Async.Error(it.message ?: "Album search failed") },
                    ))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Async.Data(emptyList()))

    /** Online playlists matching the search query. */
    val playlists: StateFlow<Async<List<OnlinePlaylist>>> = debouncedQuery
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flowOf(Async.Data(emptyList()))
            } else {
                flow {
                    emit(Async.Loading)
                    val r = runCatching { saavn.searchPlaylists(q, 12) }
                    emit(r.fold(
                        onSuccess = { Async.Data(it) },
                        onFailure = { Async.Error(it.message ?: "Playlist search failed") },
                    ))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Async.Data(emptyList()))

    /** Podcast shows matching the search query. */
    val podcasts: StateFlow<Async<List<PodcastShow>>> = debouncedQuery
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flowOf(Async.Data(emptyList()))
            } else {
                flow {
                    emit(Async.Loading)
                    val r = runCatching { saavn.searchPodcasts(q, 10) }
                    emit(r.fold(
                        onSuccess = { Async.Data(it) },
                        onFailure = { Async.Error(it.message ?: "Podcast search failed") },
                    ))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Async.Data(emptyList()))

    /** Fetch full tracklist for an online playlist by ID. */
    suspend fun getPlaylistDetails(id: String) = saavn.getPlaylistDetails(id)

    /** Fetch playable tracks/episodes for a podcast show by title. */
    suspend fun getPodcastTracks(title: String): List<Track> = saavn.search(title, 10)
}
