package com.nandu.harmonix.data.source

import android.content.Context
import com.nandu.harmonix.data.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/** One personalised "Daily Mix" — a rotating set of songs seeded by a most-played artist. */
@Serializable
data class DailyMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverUrl: String?,
    val tracks: List<Track>,
)

/**
 * On-device personalised recommendations — the local analogue of Spotify's "Made For You"
 * daily mixes. There is no recommendation backend and zero telemetry leaves the device:
 * mixes are generated purely from the local [StatsRepository] play counts and the existing
 * [MusicRepository.search] endpoint.
 *
 * A mix is built per top artist (a "<Artist> Mix"), populated by searching that artist and
 * deterministically shuffling with a per-day seed so the set stays stable for the whole day
 * (like Spotify) yet rotates tomorrow. The generated set is cached in SharedPreferences keyed
 * by the day stamp, so revisiting Home doesn't re-hit the network until the day rolls over or
 * the user's tastes shift enough to change the seed artists.
 */
@Singleton
class RecommendationRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val stats: StatsRepository,
    private val music: MusicRepository,
) {
    private val prefs = context.getSharedPreferences("harmonix_library", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Return today's daily mixes, from cache when fresh, else regenerated. Empty when there
     * isn't enough listening history yet (a brand-new user sees no shelf rather than a
     * meaningless one). Best-effort: network failures degrade to whatever mixes did build.
     */
    suspend fun dailyMixes(): List<DailyMix> {
        val seeds = topArtists()
        if (seeds.isEmpty()) return emptyList()

        val day = daysSinceEpoch()
        val signature = "$day|${seeds.joinToString(",") { it.lowercase() }}"
        cached(signature)?.let { return it }

        val mixes = coroutineScope {
            seeds.mapIndexed { index, artist ->
                async { buildMix(artist, index, day) }
            }.mapNotNull { it.await() }
        }
        if (mixes.isNotEmpty()) persist(signature, mixes)
        return mixes
    }

    /** Retrieve a specific daily mix by its unique id. */
    suspend fun getMix(id: String): DailyMix? =
        dailyMixes().firstOrNull { it.id == id }

    /** Top distinct artists by lifetime play count, requiring a minimum of real listens. */
    private fun topArtists(): List<String> =
        stats.stats.value
            .filter { it.track.artist.isNotBlank() }
            .groupBy { it.track.artist.trim() }
            .mapValues { (_, plays) -> plays.sumOf { it.count } }
            .filter { it.value >= MIN_PLAYS }
            .entries
            .sortedByDescending { it.value }
            .take(MAX_MIXES)
            .map { it.key }

    private suspend fun buildMix(artist: String, index: Int, day: Long): DailyMix? {
        val found = runCatching { music.search(artist) }.getOrDefault(emptyList())
        if (found.isEmpty()) return null
        // Deterministic per-artist, per-day ordering: stable within the day, fresh tomorrow.
        val ordered = found.shuffled(Random(day * 31 + artist.hashCode()))
        val tracks = dedupById(ordered).take(MIX_SIZE)
        if (tracks.size < MIN_MIX_SIZE) return null
        return DailyMix(
            id = "mix_${index}_${artist.lowercase().filter { it.isLetterOrDigit() }}",
            title = "$artist Mix",
            subtitle = tracks.take(3).joinToString(", ") { it.title },
            coverUrl = tracks.firstOrNull { !it.imageUrl.isNullOrBlank() }?.imageUrl,
            tracks = tracks,
        )
    }

    private fun dedupById(tracks: List<Track>): List<Track> {
        val seen = HashSet<String>()
        return tracks.filter { seen.add("${it.source}:${it.id}") }
    }

    private fun cached(signature: String): List<DailyMix>? = runCatching {
        val storedSig = prefs.getString(KEY_SIG, null) ?: return null
        if (storedSig != signature) return null
        val raw = prefs.getString(KEY_MIXES, null) ?: return null
        json.decodeFromString(ListSerializer(DailyMix.serializer()), raw).ifEmpty { null }
    }.getOrNull()

    private fun persist(signature: String, mixes: List<DailyMix>) {
        runCatching {
            prefs.edit()
                .putString(KEY_SIG, signature)
                .putString(KEY_MIXES, json.encodeToString(ListSerializer(DailyMix.serializer()), mixes))
                .apply()
        }
    }

    private fun daysSinceEpoch(): Long =
        TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())

    private companion object {
        const val KEY_SIG = "daily_mix_sig_v1"
        const val KEY_MIXES = "daily_mix_cache_v1"
        const val MAX_MIXES = 5
        const val MIX_SIZE = 25
        const val MIN_MIX_SIZE = 6
        const val MIN_PLAYS = 2
    }
}
