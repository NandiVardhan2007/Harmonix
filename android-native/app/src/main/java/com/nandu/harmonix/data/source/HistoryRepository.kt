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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Recently played" — most-recent-first, de-duplicated, capped at 20. Direct port of
 * `HistoryNotifier` in `lib/providers/history_provider.dart`.
 *
 * [push] is called by [com.nandu.harmonix.playback.PlaybackManager] every time a track
 * starts (Dart pushed from `player_provider.dart` inside the play routine). Dedup is on
 * **(id, source)**, newest is prepended, then the list is truncated to [MAX].
 *
 * Storage key `recently_played_v1` is kept from the Flutter app. (The Flutter
 * BackupRestoreService used a mismatched key `playback_history` that never round-tripped;
 * that bug is intentionally NOT reproduced — backup/restore lands in Stage 8.)
 */
@Singleton
class HistoryRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("harmonix_library", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val json = Json { ignoreUnknownKeys = true }

    private val _history = MutableStateFlow<List<Track>>(emptyList())
    val history: StateFlow<List<Track>> = _history.asStateFlow()

    init {
        scope.launch {
            runCatching {
                prefs.getString(KEY, null)?.let { raw ->
                    _history.value = json.decodeFromString(ListSerializer(Track.serializer()), raw)
                }
            }
        }
    }

    fun push(t: Track) {
        val next = (listOf(t) + _history.value.filterNot { it.id == t.id && it.source == t.source })
            .take(MAX)
        _history.value = next
        scope.launch {
            runCatching {
                prefs.edit().putString(KEY, json.encodeToString(ListSerializer(Track.serializer()), next)).apply()
            }
        }
    }

    fun clear() {
        _history.value = emptyList()
        scope.launch { runCatching { prefs.edit().remove(KEY).apply() } }
    }

    /** Replace history wholesale from a restored backup and persist. Ports the history half of restore. */
    fun restore(tracks: List<Track>) {
        val next = tracks.take(MAX)
        _history.value = next
        scope.launch {
            runCatching {
                prefs.edit().putString(KEY, json.encodeToString(ListSerializer(Track.serializer()), next)).apply()
            }
        }
    }

    /** Serialized snapshot for backup export. */
    fun historyJson(): String = json.encodeToString(ListSerializer(Track.serializer()), _history.value)

    private companion object {
        const val KEY = "recently_played_v1"
        const val MAX = 20
    }
}
