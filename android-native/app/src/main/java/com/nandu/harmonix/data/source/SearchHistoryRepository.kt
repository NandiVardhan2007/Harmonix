package com.nandu.harmonix.data.source

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recent search queries — most-recent-first, case-insensitively de-duplicated, capped at 10.
 * Backs the "Recent searches" chips shown on the Search screen before a query is typed.
 * Persisted to the shared `harmonix_library` SharedPreferences (same file as history/library)
 * under its own key so it survives restarts but stays purely local.
 */
@Singleton
class SearchHistoryRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("harmonix_library", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val json = Json { ignoreUnknownKeys = true }

    private val _recents = MutableStateFlow<List<String>>(emptyList())
    val recents: StateFlow<List<String>> = _recents.asStateFlow()

    init {
        scope.launch {
            runCatching {
                prefs.getString(KEY, null)?.let { raw ->
                    _recents.value = json.decodeFromString(ListSerializer(String.serializer()), raw)
                }
            }
        }
    }

    /** Record a submitted query. No-ops for blanks; newest wins, older duplicate removed. */
    fun push(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val next = (listOf(q) + _recents.value.filterNot { it.equals(q, ignoreCase = true) }).take(MAX)
        _recents.value = next
        persist(next)
    }

    fun remove(query: String) {
        val next = _recents.value.filterNot { it.equals(query, ignoreCase = true) }
        _recents.value = next
        persist(next)
    }

    fun clear() {
        _recents.value = emptyList()
        scope.launch { runCatching { prefs.edit().remove(KEY).apply() } }
    }

    private fun persist(list: List<String>) {
        scope.launch {
            runCatching {
                prefs.edit().putString(KEY, json.encodeToString(ListSerializer(String.serializer()), list)).apply()
            }
        }
    }

    private companion object {
        const val KEY = "recent_searches_v1"
        const val MAX = 10
    }
}
