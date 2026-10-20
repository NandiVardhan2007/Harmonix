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
import com.nandu.harmonix.data.source.StatsRepository
import com.nandu.harmonix.data.sync.SyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

import com.nandu.harmonix.data.model.OnlinePlaylist
import com.nandu.harmonix.data.model.PodcastShow

/** Spotify top pill categories for the Home screen. */
enum class HomeTabFilter { ALL, MUSIC, PODCASTS }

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
    val repository: MusicRepository,
    val collectionRepository: CollectionRepository,
    private val recommendations: RecommendationRepository,
    settingsRepository: SettingsRepository,
    historyRepository: HistoryRepository,
    statsRepository: StatsRepository,
    private val sync: SyncRepository,
) : ViewModel() {

    val collections: List<Collection> = MusicCollections.all
    val madeForYou: List<Collection> = MusicCollections.editorial

    val userName: StateFlow<String> = settingsRepository.settings
        .map { it.userName }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** Recently-played shelf, live from [HistoryRepository]. */
    val recentlyPlayed: StateFlow<List<Track>> = historyRepository.history

    /**
     * "On Repeat" — the songs the user has been replaying recently, à la Spotify. Purely
     * on-device: derived from [StatsRepository] play counts, kept to tracks played within
     * [ON_REPEAT_WINDOW_MS] with at least [ON_REPEAT_MIN_PLAYS] plays, most-played first.
     * Empty (shelf hidden) until there's enough repeat listening — no backend, no telemetry.
     */
    val onRepeat: StateFlow<List<Track>> = statsRepository.stats
        .map { stats ->
            val cutoff = System.currentTimeMillis() - ON_REPEAT_WINDOW_MS
            stats.asSequence()
                .filter { it.count >= ON_REPEAT_MIN_PLAYS && it.lastPlayedMs >= cutoff }
                .sortedWith(compareByDescending<StatsRepository.PlayStat> { it.count }.thenByDescending { it.lastPlayedMs })
                .map { it.track }
                .take(ON_REPEAT_MAX)
                .toList()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _trending = MutableStateFlow<Async<List<Track>>>(Async.Loading)
    val trending: StateFlow<Async<List<Track>>> = _trending.asStateFlow()

    /** Freshly released hits and new albums from JioSaavn. */
    private val _newReleases = MutableStateFlow<Async<List<Track>>>(Async.Loading)
    val newReleases: StateFlow<Async<List<Track>>> = _newReleases.asStateFlow()

    /** Personalised daily mixes, generated on-device from listening history (no backend). */
    private val _dailyMixes = MutableStateFlow<List<DailyMix>>(emptyList())
    val dailyMixes: StateFlow<List<DailyMix>> = _dailyMixes.asStateFlow()

    /** True while a pull-to-refresh is in flight (drives the refresh indicator). */
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Timestamp updated on every pull-to-refresh to trigger reshuffling of quick picks and shortcuts. */
    private val _refreshKey = MutableStateFlow(0L)
    val refreshKey: StateFlow<Long> = _refreshKey.asStateFlow()

    private val _tabFilter = MutableStateFlow(HomeTabFilter.ALL)
    val tabFilter: StateFlow<HomeTabFilter> = _tabFilter.asStateFlow()

    fun setTabFilter(tab: HomeTabFilter) {
        _tabFilter.value = tab
    }

    /** Featured and trending online playlists from streaming backend. */
    private val _featuredPlaylists = MutableStateFlow<List<OnlinePlaylist>>(emptyList())
    val featuredPlaylists: StateFlow<List<OnlinePlaylist>> = _featuredPlaylists.asStateFlow()

    /** Featured podcasts and talk shows. */
    private val _featuredPodcasts = MutableStateFlow<List<PodcastShow>>(emptyList())
    val featuredPodcasts: StateFlow<List<PodcastShow>> = _featuredPodcasts.asStateFlow()

    init {
        loadTrending()
        loadNewReleases()
        loadDailyMixes()
        loadFeaturedPlaylists()
        loadFeaturedPodcasts()
    }

    private companion object {
        const val ON_REPEAT_WINDOW_MS = 30L * 24 * 60 * 60 * 1000 // last 30 days
        const val ON_REPEAT_MIN_PLAYS = 3
        const val ON_REPEAT_MAX = 30
    }

    /** Best-effort personalised mixes; silent no-op when there's not enough history. */
    fun loadDailyMixes() {
        viewModelScope.launch {
            runCatching { recommendations.dailyMixes() }
                .onSuccess { _dailyMixes.value = it }
        }
    }

    fun loadTrending(forceRefresh: Boolean = false) {
        if (!forceRefresh) _trending.value = Async.Loading
        viewModelScope.launch {
            // Two-phase: show trending instantly, then fill in corrected covers.
            runCatching { repository.trending(forceRefresh = forceRefresh, enrich = false) }.fold(
                onSuccess = { base ->
                    _trending.value = Async.Data(base)
                    val enriched = runCatching { repository.enrichArtwork(base) }.getOrDefault(base)
                    if (enriched !== base && enriched != base) _trending.value = Async.Data(enriched)
                },
                onFailure = { if (_trending.value !is Async.Data) _trending.value = Async.Error(it.message ?: "Could not load") },
            )
        }
    }

    fun loadNewReleases(forceRefresh: Boolean = false) {
        if (!forceRefresh) _newReleases.value = Async.Loading
        viewModelScope.launch {
            runCatching { repository.newReleases(forceRefresh = forceRefresh, enrich = false) }.fold(
                onSuccess = { base ->
                    _newReleases.value = Async.Data(base)
                    val enriched = runCatching { repository.enrichArtwork(base) }.getOrDefault(base)
                    if (enriched !== base && enriched != base) _newReleases.value = Async.Data(enriched)
                },
                onFailure = { if (_newReleases.value !is Async.Data) _newReleases.value = Async.Error(it.message ?: "Could not load") },
            )
        }
    }

    fun loadFeaturedPlaylists(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.saavn.featuredPlaylists(forceRefresh = forceRefresh) }
                .onSuccess { _featuredPlaylists.value = it }
        }
    }

    fun loadFeaturedPodcasts(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.saavn.featuredPodcasts(forceRefresh = forceRefresh) }
                .onSuccess { _featuredPodcasts.value = it }
        }
    }

    /** Pull-to-refresh: re-fetch fresh songs, charts, and shows without clearing the current shelf to a spinner. */
    fun refresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        _refreshKey.value = System.currentTimeMillis()
        viewModelScope.launch {
            val t = launch {
                runCatching { repository.trending(forceRefresh = true) }
                    .onSuccess { _trending.value = Async.Data(it) }
            }
            val nr = launch {
                runCatching { repository.newReleases(forceRefresh = true) }
                    .onSuccess { _newReleases.value = Async.Data(it) }
            }
            val pl = launch {
                runCatching { repository.saavn.featuredPlaylists(forceRefresh = true) }
                    .onSuccess { _featuredPlaylists.value = it }
            }
            val pod = launch {
                runCatching { repository.saavn.featuredPodcasts(forceRefresh = true) }
                    .onSuccess { _featuredPodcasts.value = it }
            }
            val sy = launch {
                runCatching { sync.sync() }
            }
            t.join()
            nr.join()
            pl.join()
            pod.join()
            sy.join()
            _refreshing.value = false
        }
        loadDailyMixes()
    }
}
