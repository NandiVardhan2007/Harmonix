package com.nandu.harmonix.data.source

import android.content.Context
import com.nandu.harmonix.data.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistent play-count store powering the Listening Stats screen. Unlike
 * [HistoryRepository] (which keeps only the last 20 tracks, de-duplicated) this accumulates
 * a lifetime play count per track and never forgets past listens, so it can rank a user's
 * most-played songs and artists — the data a "Wrapped"-style summary needs.
 *
 * [record] is called by [com.nandu.harmonix.playback.PlaybackManager] each time a track
 * becomes current (right beside [HistoryRepository.push]). Counts are keyed on **(id,
 * source)**; the freshest [Track] snapshot is retained for artwork/title rendering. The
 * store is capped at [MAX_TRACKS] distinct entries (least-played, oldest evicted) to keep
 * the prefs blob bounded.
 */
@Singleton
class StatsRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    @Serializable
    data class PlayStat(
        val track: Track,
        val count: Int,
        val lastPlayedMs: Long,
    )

    private val prefs = context.getSharedPreferences("harmonix_library", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val json = Json { ignoreUnknownKeys = true }

    // Most-played first.
    private val _stats = MutableStateFlow<List<PlayStat>>(emptyList())
    val stats: StateFlow<List<PlayStat>> = _stats.asStateFlow()

    init {
        scope.launch {
            runCatching {
                prefs.getString(KEY, null)?.let { raw ->
                    _stats.value = json.decodeFromString(ListSerializer(PlayStat.serializer()), raw)
                        .sortedByDescending { it.count }
                }
            }
        }
    }

    /** Increment the lifetime play count for [t] and persist. */
    fun record(t: Track) {
        val now = System.currentTimeMillis()
        val existing = _stats.value
        val idx = existing.indexOfFirst { it.track.id == t.id && it.track.source == t.source }
        val merged = if (idx >= 0) {
            existing.toMutableList().also {
                val prev = it[idx]
                it[idx] = prev.copy(track = t, count = prev.count + 1, lastPlayedMs = now)
            }
        } else {
            existing + PlayStat(track = t, count = 1, lastPlayedMs = now)
        }
        val next = merged
            .sortedWith(compareByDescending<PlayStat> { it.count }.thenByDescending { it.lastPlayedMs })
            .take(MAX_TRACKS)
        _stats.value = next
        scope.launch {
            runCatching {
                prefs.edit().putString(KEY, json.encodeToString(ListSerializer(PlayStat.serializer()), next)).apply()
            }
        }
    }

    fun clear() {
        _stats.value = emptyList()
        scope.launch { runCatching { prefs.edit().remove(KEY).apply() } }
    }

    private companion object {
        const val KEY = "play_stats_v1"
        const val MAX_TRACKS = 500
    }
}
