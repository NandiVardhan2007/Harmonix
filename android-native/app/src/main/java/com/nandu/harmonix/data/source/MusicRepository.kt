package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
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
    private val artworkEnricher: ArtworkEnricher,
) {
    private val sources: List<MusicSource> get() = listOf(saavn, youtube, audius)

    /**
     * Swap the (often wrong) YouTube video thumbnail for a real album cover on YT-source
     * tracks. Runs [ArtworkEnricher] in parallel over the first [limit] YouTube results
     * only; the enricher matches strictly (a mismatch keeps the original) and memo-caches,
     * so repeat queries are instant. Bounded by an overall timeout so a slow catalogue
     * never holds up the result list — on timeout the un-enriched list is returned as-is.
     */
    private suspend fun enrichYouTubeArt(tracks: List<Track>, limit: Int = 14): List<Track> {
        if (tracks.none { it.source == Track.SOURCE_YOUTUBE }) return tracks
        return withTimeoutOrNull(5000) {
            coroutineScope {
                var budget = limit
                tracks.map { t ->
                    if (t.source == Track.SOURCE_YOUTUBE && budget-- > 0) {
                        async {
                            val art = runCatching { artworkEnricher.fetchArtwork(t.title, t.artist) }.getOrNull()
                            if (!art.isNullOrEmpty()) t.copy(imageUrl = art) else t
                        }
                    } else {
                        async { t }
                    }
                }.map { it.await() }
            }
        } ?: tracks
    }

    /**
     * The raw ordered source list [saavn, youtube, audius] for callers that need the
     * un-ranked per-query results (e.g. [CollectionRepository], which ports Dart's
     * `collectionTracksProvider` that searched sources directly without rankAndMerge).
     */
    val rawSources: List<MusicSource> get() = sources

    /** [filter] is one of "all" | "saavn" | "youtube" | "audius". */
    /**
     * [enrich] controls the YouTube-artwork pass. Callers that want results on screen
     * instantly should pass `enrich = false` for the first emission, then call
     * [enrichArtwork] on the result and re-emit — so covers fill in without making the
     * user wait for them (the two-phase pattern used by Search/Home).
     */
    suspend fun search(query: String, filter: String = "all", enrich: Boolean = true): List<Track> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        val ranked = when (filter) {
            "saavn" -> rankAndMerge(runCatching { saavn.search(q, 30) }.getOrDefault(emptyList()), q)
            "youtube" -> rankAndMerge(runCatching { youtube.search(q, 30) }.getOrDefault(emptyList()), q)
            "audius" -> rankAndMerge(runCatching { audius.search(q, 30) }.getOrDefault(emptyList()), q)
            else -> {
                val batch = coroutineScope {
                    sources.map { s ->
                        async {
                            val timeout = if (s is SaavnSource) 4000L else 2200L
                            withTimeoutOrNull(timeout) {
                                runCatching { s.search(q, 20) }.getOrDefault(emptyList())
                            } ?: emptyList()
                        }
                    }.map { it.await() }
                }
                rankAndMerge(batch.flatten(), q)
            }
        }
        return if (enrich) enrichYouTubeArt(ranked) else ranked
    }

    /** Public two-phase hook: swap wrong YouTube thumbnails for real album art. */
    suspend fun enrichArtwork(tracks: List<Track>): List<Track> = enrichYouTubeArt(tracks)

    suspend fun trending(forceRefresh: Boolean = false, enrich: Boolean = true): List<Track> {
        val results = coroutineScope {
            sources.map { s ->
                async {
                    val timeout = if (s is SaavnSource) 4500L else 2500L
                    withTimeoutOrNull(timeout) {
                        runCatching { s.trending(forceRefresh = forceRefresh) }.getOrDefault(emptyList())
                    } ?: emptyList()
                }
            }.map { it.await() }
        }
        val merged = rankAndMerge(results.flatten(), "")
        if (merged.isNotEmpty()) return if (enrich) enrichYouTubeArt(merged) else merged
        return runCatching { saavn.search("top hits telugu tamil global") }.getOrDefault(emptyList())
    }

    suspend fun newReleases(forceRefresh: Boolean = false, enrich: Boolean = true): List<Track> {
        val tracks = runCatching { saavn.newReleases(limit = 30, forceRefresh = forceRefresh) }.getOrDefault(emptyList())
        if (tracks.isNotEmpty()) return if (enrich) enrichYouTubeArt(tracks) else tracks
        return emptyList()
    }

    /**
     * Build a "radio" continuation for [seed] — the tracks to append when the queue runs
     * dry and autoplay is on. Best-effort aggregation over existing sources (there is no
     * real recommendations API):
     *   1. YouTube's own related/up-next items for the seed (real autoplay data).
     *   2. Songs by the same artist ([search] on artist name).
     * Deduped by cleaned song key, with everything in [exclude] filtered out (the seed
     * and anything already queued). Returns up to [limit] tracks; may be empty.
     */
    suspend fun station(seed: Track, exclude: Set<String> = emptySet(), limit: Int = 20): List<Track> {
        val (related, byArtist) = coroutineScope {
            val r = async { runCatching { youtube.relatedTo(seed, 15) }.getOrDefault(emptyList()) }
            val a = async {
                val artist = seed.artist.trim()
                if (artist.isEmpty()) emptyList()
                else runCatching { search(artist) }.getOrDefault(emptyList())
            }
            r.await() to a.await()
        }
        val seen = HashSet<String>()
        val out = ArrayList<Track>()
        for (t in related + byArtist) {
            val key = cleanSongKey(t)
            if (key in exclude) continue
            if (!seen.add(key)) continue
            out.add(t)
            if (out.size >= limit) break
        }
        return out
    }

    /** Public form of the internal dedup key, so callers can build an [exclude] set. */
    fun songKey(track: Track): String = cleanSongKey(track)

    /** Invalidate cached stream URL for a track when a playback failure occurs. */
    fun invalidateStreamCache(track: Track) {
        if (track.source == Track.SOURCE_SAAVN) {
            saavn.invalidateCache(track.id)
        }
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
