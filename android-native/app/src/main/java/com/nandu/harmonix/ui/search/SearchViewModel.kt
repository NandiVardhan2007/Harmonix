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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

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
    private val saavn: SaavnSource,
    val collectionRepository: CollectionRepository,
) : ViewModel() {

    /** Curated set for the pre-query browse grid. */
    val collections: List<Collection> = MusicCollections.all

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    fun setQuery(value: String) {
        _query.value = value
    }

    private val debouncedQuery = _query
        .map { it.trim() }
        .distinctUntilChanged()
        .debounce { if (it.isEmpty()) 0L else 220L }

    /** Ranked, merged song results across all three sources (via [MusicRepository.search]). */
    val results: StateFlow<Async<List<Track>>> = debouncedQuery
        .flatMapLatest { q ->
            if (q.isEmpty()) {
                flowOf(Async.Data(emptyList()))
            } else {
                flow {
                    emit(Async.Loading)
                    val r = runCatching { repository.search(q) }
                    emit(r.fold(
                        onSuccess = { Async.Data(it) },
                        onFailure = { Async.Error(it.message ?: "Search failed") },
                    ))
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
}
