package com.nandu.harmonix.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.source.StatsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** One artist ranked by summed play count across their tracks. */
data class ArtistStat(val name: String, val plays: Int, val imageUrl: String?)

/**
 * Read-only projection of [StatsRepository] for the Listening Stats screen: the most-played
 * songs, artists aggregated by summed play count, and the lifetime total.
 */
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val repository: StatsRepository,
) : ViewModel() {

    val topTracks: StateFlow<List<Track>> = repository.stats
        .map { list -> list.take(TOP_N).map { it.track } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topArtists: StateFlow<List<ArtistStat>> = repository.stats
        .map { list ->
            list.groupBy { it.track.artist.trim() }
                .filterKeys { it.isNotEmpty() }
                .map { (name, stats) ->
                    ArtistStat(
                        name = name,
                        plays = stats.sumOf { it.count },
                        imageUrl = stats.maxByOrNull { it.count }?.track?.imageUrl,
                    )
                }
                .sortedByDescending { it.plays }
                .take(TOP_N)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalPlays: StateFlow<Int> = repository.stats
        .map { list -> list.sumOf { it.count } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val uniqueTracks: StateFlow<Int> = repository.stats
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun clear() = repository.clear()

    private companion object {
        const val TOP_N = 25
    }
}
