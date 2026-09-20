package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Aggregates the three music sources and applies relevance ranking. Replaces
 * `buildSources()` + `searchProvider` + `trendingProvider` from the Flutter app.
 *
 * Source order is significant and matches Dart's `buildSources()`:
 * [saavn] (0), [youtube] (1), [audius] (2).
 */
@Singleton
class MusicRepository @Inject constructor(
    val saavn: SaavnSource,
    val youtube: YouTubeSearchSource,
    val audius: AudiusSource,
) {
    private val sources: List<MusicSource> get() = listOf(saavn, youtube, audius)

    /**
     * The raw ordered source list [saavn, youtube, audius] for callers that need the
     * un-ranked per-query results (e.g. [CollectionRepository], which ports Dart's
     * `collectionTracksProvider` that searched sources directly without rankAndMerge).
     */
    val rawSources: List<MusicSource> get() = sources

    /** [filter] is one of "all" | "saavn" | "youtube" | "audius". */
    suspend fun search(query: String, filter: String = "all"): List<Track> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        return when (filter) {
            "saavn" -> rankAndMerge(runCatching { saavn.search(q, 30) }.getOrDefault(emptyList()), q)
            "youtube" -> rankAndMerge(runCatching { youtube.search(q, 30) }.getOrDefault(emptyList()), q)
            "audius" -> rankAndMerge(runCatching { audius.search(q, 30) }.getOrDefault(emptyList()), q)
            else -> {
                val batch = coroutineScope {
                    sources.map { s -> async { runCatching { s.search(q, 20) }.getOrDefault(emptyList()) } }
                        .map { it.await() }
                }
                rankAndMerge(batch.flatten(), q)
            }
        }
    }

    suspend fun trending(): List<Track> {
        val results = coroutineScope {
            sources.map { s -> async { runCatching { s.trending() }.getOrDefault(emptyList()) } }
                .map { it.await() }
        }
        val merged = rankAndMerge(results.flatten(), "")
        if (merged.isNotEmpty()) return merged
        return runCatching { saavn.search("top hits telugu tamil global") }.getOrDefault(emptyList())
    }

    /** Resolve a track to a playable stream via its owning source. */
    suspend fun resolve(track: Track, dataSaver: Boolean = false): Track = when (track.source) {
        Track.SOURCE_AUDIUS -> audius.resolve(track, dataSaver)
        Track.SOURCE_YOUTUBE -> youtube.resolve(track, dataSaver)
        else -> saavn.resolve(track, dataSaver)
    }

    /**
     * Dedup by cleaned song key, then bucket into exact-title / artist-contains /
     * other and concatenate. Ported verbatim from `_rankAndMerge`.
     */
    private fun rankAndMerge(all: List<Track>, query: String): List<Track> {
        val seenKeys = HashSet<String>()
        val exact = ArrayList<Track>()
        val artist = ArrayList<Track>()
        val other = ArrayList<Track>()
        val qLower = query.lowercase().trim()

        for (t in all) {
            if (!seenKeys.add(cleanSongKey(t))) continue
            val tTitle = t.title.lowercase().trim()
            val tArtist = t.artist.lowercase().trim()
            when {
                qLower.isNotEmpty() && (tTitle == qLower || tTitle.startsWith(qLower)) -> exact.add(t)
                qLower.isNotEmpty() && tArtist.contains(qLower) -> artist.add(t)
                else -> other.add(t)
            }
        }
        return exact + artist + other
    }

    private val fromTag = Regex("\\(from\\s+[^)]+\\)", RegexOption.IGNORE_CASE)
    private val bracketTag = Regex("\\[[^\\]]*\\]|\\([^)]*\\)")
    private val nonAlnum = Regex("[^a-z0-9]")
    private val artistSplit = Regex("[,&•|]")

    /** Dedup key "<cleanedTitle>|<primaryArtist>". Ported verbatim from `_cleanSongKey`. */
    private fun cleanSongKey(t: Track): String {
        var title = t.title.lowercase()
        title = title.replace(fromTag, "")
        title = title.replace(bracketTag, "")
        title = title.replace(nonAlnum, "").trim()
        if (title.isEmpty()) {
            title = t.title.lowercase().replace(nonAlnum, "")
        }
        var primaryArtist = t.artist.lowercase().split(artistSplit).first().trim()
        primaryArtist = primaryArtist.replace(nonAlnum, "")
        return "$title|$primaryArtist"
    }
}
