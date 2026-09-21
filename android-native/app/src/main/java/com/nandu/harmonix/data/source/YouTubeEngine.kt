package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.remote.NewPipeDownloader
import com.nandu.harmonix.data.remote.arr
import com.nandu.harmonix.data.remote.asObj
import com.nandu.harmonix.data.remote.int
import com.nandu.harmonix.data.remote.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single NewPipeExtractor-backed engine that powers both [YouTubeSearchSource]
 * (repository source index 1) and [YouTubeFallbackImpl] (cross-source fallback for
 * [SaavnSource]). Faithful port of `YouTubeMusicSource` from
 * `lib/services/youtube_source.dart`.
 *
 * Behaviour preserved from Dart:
 * - search appends " audio" unless the query already mentions audio/song;
 * - resolve prefers the LOWEST-bitrate audio-only stream (fastest load), caches by
 *   video id, and on failure falls back across three Piped instances;
 * - title cleaning strips "(Official … Video)/(Lyrics)/(Audio)/(HD)/(4K)" clutter,
 *   artist strips " - Topic"/"VEVO", thumbnail falls back to hqdefault.
 *
 * Timeouts differ by mechanism, not intent: Dart used per-call `.timeout(...)`; here
 * the NewPipe path is bounded by [NewPipeDownloader]'s OkHttp call timeouts and the
 * Piped path by [AppHttp]'s per-call timeout. All extraction is blocking, so every
 * public method runs on [Dispatchers.IO].
 */
@Singleton
class YouTubeEngine @Inject constructor(
    private val http: AppHttp,
    downloader: NewPipeDownloader,
) {

    init {
        // NewPipe.init sets a static Downloader and must run once before any
        // extraction. Hilt constructs this @Singleton exactly once; the guard is
        // cheap insurance against any accidental re-init.
        ensureInit(downloader)
    }

    /** video id -> resolved http stream url (was Dart's static `_cache`). */
    private val streamCache = ConcurrentHashMap<String, String>()

    // ---- search / trending -------------------------------------------------

    suspend fun search(query: String, limit: Int = 20): List<Track> = withContext(Dispatchers.IO) {
        try {
            val q = query.lowercase()
            val searchQuery = if (q.contains("audio") || q.contains("song")) query else "$query audio"

            val extractor = ServiceList.YouTube.getSearchExtractor(searchQuery)
            extractor.fetchPage()
            extractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .take(limit)
                .map { toTrack(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun trending(limit: Int = 20): List<Track> = search("top hits audio global", limit)

    /**
     * NewPipe playlist extraction — the fallback for the YouTube importer when web-page
     * `ytInitialData` scraping yields nothing (ports the `youtube_explode` fallback in
     * `YouTubeImportService.parseYouTubeUrl`). Returns `(playlistTitle, tracks)`; each
     * track is a YouTube-source [Track] with a bare video id, unresolved stream, and
     * hqdefault thumbnail fallback. Empty list on any failure.
     */
    suspend fun playlistItems(playlistId: String, limit: Int = 150): Pair<String, List<Track>> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://www.youtube.com/playlist?list=$playlistId"
                val info = org.schabi.newpipe.extractor.playlist.PlaylistInfo.getInfo(ServiceList.YouTube, url)
                val title = info.name?.takeIf { it.isNotBlank() } ?: "Imported YouTube Playlist"
                val tracks = info.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .take(limit)
                    .map { toTrack(it) }
                title to tracks
            } catch (_: Exception) {
                "Imported YouTube Playlist" to emptyList()
            }
        }

    /**
     * Related/up-next items for a YouTube track — the data that powers YouTube's own
     * autoplay radio. Resolves the seed's [StreamInfo] and maps its related stream items
     * to unresolved [Track]s. Empty list for non-YouTube seeds or any failure.
     */
    suspend fun relatedTo(track: Track, limit: Int = 15): List<Track> = withContext(Dispatchers.IO) {
        val id = videoId(track) ?: return@withContext emptyList()
        try {
            val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl(id))
            info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .take(limit)
                .map { toTrack(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ---- resolution --------------------------------------------------------

    /** Resolve a real, full-length audio stream URL for a YouTube track. */
    suspend fun resolve(track: Track): Track = withContext(Dispatchers.IO) {
        val existing = track.streamUrl
        if (existing != null && existing.startsWith("http") && !existing.contains("jiotunepreview")) {
            return@withContext track
        }

        val id = videoId(track)
            ?: return@withContext searchAndResolve("${track.title} ${track.artist}", track) ?: track

        streamCache[id]?.let { cached ->
            return@withContext track.copy(streamUrl = cached)
        }

        // 1. Direct NewPipe stream resolution (lowest bitrate for fastest load).
        try {
            val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl(id))
            val url = pickLowestBitrateAudioUrl(info.audioStreams)
            if (url != null) {
                streamCache[id] = url
                return@withContext track.copy(streamUrl = url)
            }
        } catch (_: Exception) {
        }

        // 2. Multi-instance Piped fallback.
        pipedResolve(id)?.let { url ->
            streamCache[id] = url
            return@withContext track.copy(streamUrl = url)
        }

        track
    }

    /** Search YouTube by [query] and resolve the first playable audio stream. */
    suspend fun searchAndResolve(query: String, original: Track?): Track? {
        try {
            val results = search(query, limit = 3)
            val first = results.firstOrNull()
            if (first != null) {
                val resolved = resolve(first)
                val url = resolved.streamUrl
                if (url != null && url.startsWith("http")) {
                    return if (original != null) {
                        original.copy(streamUrl = url, durationMs = original.durationMs ?: resolved.durationMs)
                    } else {
                        resolved
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    // ---- internals ---------------------------------------------------------

    private fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    /** Bare 11-char video id from a Track, or null (non-YouTube / unusable). */
    private fun videoId(t: Track): String? {
        if (t.source != Track.SOURCE_YOUTUBE) return null
        val id = t.id
        if (id.isEmpty()) return null
        // toTrack stores a bare id; extract defensively in case a full url slipped in.
        return if (id.startsWith("http")) extractVideoId(id) else id
    }

    private fun pickLowestBitrateAudioUrl(streams: List<AudioStream>): String? {
        if (streams.isEmpty()) return null
        val playable = streams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .ifEmpty { streams.filter { it.isUrl } }
        val chosen = playable.minByOrNull { it.effectiveBitrate() } ?: return null
        val url = chosen.content
        return if (url != null && url.startsWith("http")) url else null
    }

    private fun AudioStream.effectiveBitrate(): Int {
        if (averageBitrate > 0) return averageBitrate
        if (bitrate > 0) return bitrate
        return Int.MAX_VALUE // unknown bitrate sorts last, never picked as "lowest"
    }

    private suspend fun pipedResolve(id: String): String? {
        for (base in PIPED_INSTANCES) {
            try {
                val res = http.getJson("$base/streams/$id", ttlMs = 0, timeoutMs = 2000)
                val audioStreams = res.arr("audioStreams") ?: continue
                if (audioStreams.isEmpty()) continue

                // Sort by bitrate ascending (lowest first, for fast load).
                val sorted = audioStreams.mapNotNull { it.asObj() }
                    .sortedBy { it.int("bitrate") ?: 0 }
                if (sorted.isEmpty()) continue

                val best = sorted.firstOrNull { s ->
                    s.str("format") == "M4A" || s.str("mimeType")?.contains("audio/mp4") == true
                } ?: sorted.first()

                val url = best.str("url")
                if (url != null && url.startsWith("http")) return url
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun toTrack(v: StreamInfoItem): Track {
        val rawTitle = (v.name ?: "").trim()
        var cleaned = rawTitle
        for (regex in TITLE_CLEANERS) cleaned = cleaned.replace(regex, "")
        cleaned = cleaned.trim()

        val id = extractVideoId(v.url ?: "") ?: ""
        val thumb = v.thumbnails.maxByOrNull { it.height }?.url?.takeIf { it.isNotEmpty() }
            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"

        val artist = (v.uploaderName ?: "")
            .replace(" - Topic", "")
            .replace("VEVO", "")
            .trim()

        val durationSec = v.duration
        return Track(
            id = id,
            title = if (cleaned.isEmpty()) rawTitle else cleaned,
            artist = artist,
            album = "YouTube Music",
            imageUrl = thumb,
            streamUrl = null,
            source = Track.SOURCE_YOUTUBE,
            durationMs = if (durationSec > 0) durationSec * 1000 else null,
        )
    }

    private fun extractVideoId(url: String): String? {
        WATCH_V.find(url)?.groupValues?.get(1)?.let { return it }
        SHORT_LINK.find(url)?.groupValues?.get(1)?.let { return it }
        return null
    }

    companion object {
        @Volatile
        private var initialized = false

        @Synchronized
        private fun ensureInit(downloader: NewPipeDownloader) {
            if (initialized) return
            NewPipe.init(downloader)
            initialized = true
        }

        private val PIPED_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.privacydev.net",
            "https://pipedapi.tokhmi.xyz",
        )

        private val WATCH_V = Regex("[?&]v=([A-Za-z0-9_-]{11})")
        private val SHORT_LINK = Regex("youtu\\.be/([A-Za-z0-9_-]{11})")

        // Ported from Dart `_toTrack` title-clean regexes (case-insensitive).
        private val TITLE_CLEANERS = listOf(
            Regex("\\s*[(\\[]Official (Music )?Video[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Official Audio[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Lyrics? Video[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Lyrics?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Audio[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]HD[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]4K[)\\]]", RegexOption.IGNORE_CASE),
        )
    }
}
