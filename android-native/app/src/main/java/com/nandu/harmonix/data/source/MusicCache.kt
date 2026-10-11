package com.nandu.harmonix.data.source

import android.content.Context
import com.nandu.harmonix.data.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Two-tier cache (L1 RAM + L2 persistent). Ported from `lib/services/music_cache.dart`.
 * L1 is a 250-entry FIFO map; L2 is SharedPreferences under the `harmonix_cache_`
 * prefix with a `{exp, data}` envelope. Track TTLs: 12h default for track lists.
 */
@Singleton
class MusicCache @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("harmonix_music_cache", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private data class MemEntry(val data: List<Track>, val expiry: Long)

    // Insertion-ordered for FIFO eviction (matches Dart's `.keys.first`).
    private val memory = LinkedHashMap<String, MemEntry>()

    @Serializable
    private data class DiskEnvelope(val exp: Long, val data: List<Track>)

    companion object {
        private const val MAX_MEMORY_ENTRIES = 250
        private const val DISK_PREFIX = "harmonix_cache_"
        const val TTL_12H = 12 * 60 * 60 * 1000L
        const val TTL_3H = 3 * 60 * 60 * 1000L
        const val TTL_4H = 4 * 60 * 60 * 1000L
        const val TTL_24H = 24 * 60 * 60 * 1000L
    }

    @Synchronized
    fun putTracks(key: String, tracks: List<Track>, ttlMs: Long = TTL_12H) {
        // Evict down to the cap BEFORE inserting so the map never exceeds MAX_MEMORY_ENTRIES
        // (the old `> MAX` check let it settle one entry over the limit).
        while (memory.size >= MAX_MEMORY_ENTRIES) {
            val oldest = memory.keys.firstOrNull() ?: break
            memory.remove(oldest)
        }
        val expiry = System.currentTimeMillis() + ttlMs
        memory[key] = MemEntry(tracks, expiry)
        try {
            val envelope = DiskEnvelope(expiry, tracks)
            prefs.edit().putString("$DISK_PREFIX$key", json.encodeToString(envelope)).apply()
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun getTracks(key: String): List<Track>? {
        val now = System.currentTimeMillis()
        memory[key]?.let { if (now < it.expiry) return it.data }

        return try {
            val raw = prefs.getString("$DISK_PREFIX$key", null) ?: return null
            val envelope = json.decodeFromString<DiskEnvelope>(raw)
            if (now < envelope.exp) {
                memory[key] = MemEntry(envelope.data, envelope.exp)
                envelope.data
            } else null
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun purgeExpired() {
        val now = System.currentTimeMillis()
        memory.entries.removeAll { now >= it.value.expiry }
    }

    /** Wipe all cached track lists (RAM + persisted). Used by Settings → Clear cache. */
    @Synchronized
    fun clearAll() {
        memory.clear()
        try {
            val keys = prefs.all.keys.filter { it.startsWith(DISK_PREFIX) }
            prefs.edit().apply { keys.forEach { remove(it) } }.apply()
        } catch (_: Exception) {
        }
    }
}
