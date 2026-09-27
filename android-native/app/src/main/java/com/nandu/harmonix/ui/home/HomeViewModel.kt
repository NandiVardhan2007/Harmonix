package com.nandu.harmonix.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.Collection
import com.nandu.harmonix.data.model.MusicCollections
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.source.CollectionRepository
import com.nandu.harmonix.data.source.DailyMix
import com.nandu.harmonix.data.source.HistoryRepository
import com.nandu.harmonix.data.source.MusicRepository
import com.nandu.harmonix.data.source.RecommendationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Loading state for an async list, mirroring Flutter's AsyncValue. */
sealed interface Async<out T> {
    data object Loading : Async<Nothing>
    data class Data<T>(val value: T) : Async<T>
    data class Error(val message: String) : Async<Nothing>
}

/**
 * Home screen state. Ports `home_screen.dart` + `trendingProvider`.
 *
 * [trending] loads once when the ViewModel is created (survives tab switches — the tab's
 * nav entry keeps this VM, matching the Flutter `AutomaticKeepAlive`). [collections] is
 * the static curated set; [madeForYou] is its editorial subset for the shelf.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: MusicRepository,
    val collectionRepository: CollectionRepository,
    private val recommendations: RecommendationRepository,
    settingsRepository: SettingsRepository,
    historyRepository: HistoryRepository,
) : ViewModel() {

    val collections: List<Collection> = MusicCollections.all
    val madeForYou: List<Collection> = MusicCollections.editorial

    val userName: StateFlow<String> = settingsRepository.settings
        .map { it.userName }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** Recently-played shelf, live from [HistoryRepository]. */
    val recentlyPlayed: StateFlow<List<Track>> = historyRepository.history

    private val _trending = MutableStateFlow<Async<List<Track>>>(Async.Loading)
    val trending: StateFlow<Async<List<Track>>> = _trending.asStateFlow()

    /** Personalised daily mixes, generated on-device from listening history (no backend). */
    private val _dailyMixes = MutableStateFlow<List<DailyMix>>(emptyList())
    val dailyMixes: StateFlow<List<DailyMix>> = _dailyMixes.asStateFlow()

    /** True while a pull-to-refresh is in flight (drives the refresh indicator). */
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init {
        loadTrending()
        loadDailyMixes()
    }

    /** Best-effort personalised mixes; silent no-op when there's not enough history. */
    fun loadDailyMixes() {
        viewModelScope.launch {
            runCatching { recommendations.dailyMixes() }
                .onSuccess { _dailyMixes.value = it }
        }
    }

    fun loadTrending() {
        _trending.value = Async.Loading
        viewModelScope.launch {
            // Two-phase: show trending instantly, then fill in corrected covers.
            runCatching { repository.trending(enrich = false) }.fold(
                onSuccess = { base ->
                    _trending.value = Async.Data(base)
                    val enriched = runCatching { repository.enrichArtwork(base) }.getOrDefault(base)
                    if (enriched !== base && enriched != base) _trending.value = Async.Data(enriched)
                },
                onFailure = { _trending.value = Async.Error(it.message ?: "Could not load") },
            )
        }
    }

    /** Pull-to-refresh: re-fetch trending (force) without clearing the current shelf to a spinner. */
    fun refresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            val result = runCatching { repository.trending(forceRefresh = true) }
            result.onSuccess { _trending.value = Async.Data(it) }
                .onFailure { if (_trending.value !is Async.Data) _trending.value = Async.Error(it.message ?: "Could not load") }
            _refreshing.value = false
        }
        loadDailyMixes()
    }
}
