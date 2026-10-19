package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.remote.asArr
import com.nandu.harmonix.data.remote.asObj
import com.nandu.harmonix.data.remote.obj
import com.nandu.harmonix.data.remote.str
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Audius source — free decentralized streaming via the Audius Discovery Node
 * network. Ported from `lib/services/audius_source.dart`. Uses a sticky active-node
 * index that advances to the last node that returned data (failover round-robin).
 */
@Singleton
class AudiusSource @Inject constructor(
    private val http: AppHttp,
    private val cache: MusicCache,
) : MusicSource {

    override val name = "Audius"

    private val resolvedUrlCache = ConcurrentHashMap<String, String>()

    // Sticky index — shared across calls (was a static field in Dart).
    @Volatile
    private var activeNodeIndex = 0

    private val activeNode: String
        get() = DISCOVERY_NODES[activeNodeIndex % DISCOVERY_NODES.size]

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    override suspend fun search(query: String, limit: Int): List<Track> {
        val cleanQ = query.trim()
        if (cleanQ.isEmpty()) return emptyList()

        val cacheKey = "audius_search_${cleanQ.lowercase()}_$limit"
        cache.getTracks(cacheKey)?.takeIf { it.isNotEmpty() }?.let { return it }

        val maxAttempts = minOf(2, DISCOVERY_NODES.size)
        for (attempt in 0 until maxAttempts) {
            val idx = (activeNodeIndex + attempt) % DISCOVERY_NODES.size
            val node = DISCOVERY_NODES[idx]
            try {
                val url = "$node/v1/tracks/search?query=${enc(cleanQ)}&app_name=$APP_NAME&limit=$limit"
                val json = http.getJson(url, timeoutMs = 1800)
                val data = json["data"].asArr()
                if (data.isNotEmpty()) {
                    activeNodeIndex = idx
                    val tracks = data.mapNotNull { it.asObj() }
                        .map { toTrack(it, node) }
                        .filter { it.id.isNotEmpty() && it.title.isNotEmpty() }
                    if (tracks.isNotEmpty()) {
                        cache.putTracks(cacheKey, tracks, ttlMs = MusicCache.TTL_3H)
                        return tracks
                    }
                }
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    override suspend fun trending(limit: Int, forceRefresh: Boolean): List<Track> {
        val cacheKey = "audius_trending"
        if (!forceRefresh) {
            cache.getTracks(cacheKey)?.takeIf { it.isNotEmpty() }?.let { return it }
        }

        val maxAttempts = minOf(2, DISCOVERY_NODES.size)
        for (attempt in 0 until maxAttempts) {
            val idx = (activeNodeIndex + attempt) % DISCOVERY_NODES.size
            val node = DISCOVERY_NODES[idx]
            try {
                val url = "$node/v1/tracks/trending?app_name=$APP_NAME&limit=$limit"
                val json = http.getJson(url, timeoutMs = 1800)
                val data = json["data"].asArr()
                if (data.isNotEmpty()) {
                    activeNodeIndex = idx
                    val tracks = data.mapNotNull { it.asObj() }.map { toTrack(it, node) }
                    if (tracks.isNotEmpty()) {
                        cache.putTracks(cacheKey, tracks, ttlMs = MusicCache.TTL_4H)
                        return tracks
                    }
                }
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    override suspend fun resolve(track: Track, dataSaver: Boolean): Track {
        if (track.streamUrl?.startsWith("http") == true) return track
        resolvedUrlCache[track.id]?.let { return track.copy(streamUrl = it) }

        val directStreamUrl = "$activeNode/v1/tracks/${track.id}/stream?app_name=$APP_NAME"
        resolvedUrlCache[track.id] = directStreamUrl
        return track.copy(streamUrl = directStreamUrl)
    }

    private fun toTrack(item: JsonObject, node: String): Track {
        val id = item.str("id") ?: ""
        val title = (item.str("title") ?: "Unknown").trim()
        val user = item.obj("user")
        val artist = (user.str("name") ?: user.str("handle") ?: "Audius Artist").trim()

        val artwork = item.obj("artwork")
        val imageUrl = artwork.str("1000x1000")
            ?: artwork.str("480x480")
            ?: artwork.str("150x150")

        val durationSec = item.str("duration")?.trim()?.toLongOrNull() ?: 0L
        val directStreamUrl = "$node/v1/tracks/$id/stream?app_name=$APP_NAME"
        if (id.isNotEmpty()) resolvedUrlCache[id] = directStreamUrl

        return Track(
            id = id,
            title = title,
            artist = artist,
            album = item.str("genre") ?: "Audius Original",
            imageUrl = imageUrl,
            streamUrl = directStreamUrl,
            source = Track.SOURCE_AUDIUS,
            durationMs = if (durationSec > 0) durationSec * 1000 else null,
        )
    }

    companion object {
        private const val APP_NAME = "Harmonix"
        private val DISCOVERY_NODES = listOf(
            "https://discoveryprovider.audius.co",
            "https://audius-discovery-1.cultur3stake.com",
            "https://audius-discovery-2.cultur3stake.com",
            "https://discoveryprovider2.audius.co",
        )
    }
}
