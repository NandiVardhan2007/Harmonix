package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.remote.arr
import com.nandu.harmonix.data.remote.asObj
import com.nandu.harmonix.data.remote.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Short looping "canvas" visualizer video for the now-playing screen. Direct port of
 * `CanvasService`. Resolves, in order: a public Spotify-Canvas mirror → a low-res muxed
 * MP4 from YouTube (via NewPipe, so no youtube_explode dependency) → a Piped video-stream
 * fallback across the same instances [YouTubeEngine] uses. Results (incl. misses) are
 * memo-cached by track id, and per-key in-flight de-duplication mirrors Dart's `_inFlight`.
 */
@Singleton
class CanvasRepository @Inject constructor(
    private val http: AppHttp,
    private val youtubeEngine: YouTubeEngine,
) {
    private val cache = ConcurrentHashMap<String, String>() // id -> url ("" = known miss)
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    /** Looping canvas/video URL for [track], or null if none. Ports `getCanvasUrl`. */
    suspend fun getCanvasUrl(track: Track): String? = withContext(Dispatchers.IO) {
        val key = track.id
        cache[key]?.let { return@withContext it.ifEmpty { null } }
        if (!inFlight.add(key)) return@withContext null

        try {
            fetchSpotifyCanvas(track)?.let { cache[key] = it; return@withContext it }
            fetchYouTubeVideoStream(track)?.let { cache[key] = it; return@withContext it }
            fetchPipedVideoStream(track)?.let { cache[key] = it; return@withContext it }
            cache[key] = ""
            null
        } catch (_: Exception) {
            null
        } finally {
            inFlight.remove(key)
        }
    }

    private suspend fun fetchSpotifyCanvas(track: Track): String? {
        return runCatching {
            val q = enc("${track.title} ${track.artist}")
            val data = http.getJson("https://spotify-canvas.vercel.app/api/canvas?q=$q", ttlMs = 0, timeoutMs = 3000)
            data.str("canvas_url")?.takeIf { it.startsWith("http") }
        }.getOrNull()
    }

    private suspend fun fetchYouTubeVideoStream(track: Track): String? {
        return runCatching {
            val videoId = resolveVideoId(track) ?: return null
            val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            val muxedMp4 = info.videoStreams
                .filter { it.isUrl && (it.format?.name?.equals("MPEG_4", true) == true || it.content?.startsWith("http") == true) }
                .sortedBy { resolutionHeight(it) }
            if (muxedMp4.isNotEmpty()) {
                val best = muxedMp4.firstOrNull { resolutionHeight(it) >= 360 } ?: muxedMp4.first()
                return best.content?.takeIf { it.startsWith("http") }
            }
            info.videoStreams.firstOrNull { it.isUrl }?.content?.takeIf { it.startsWith("http") }
        }.getOrNull()
    }

    private suspend fun fetchPipedVideoStream(track: Track): String? {
        return runCatching {
            var videoId = resolveVideoId(track)
            if (videoId == null) {
                val q = enc("${track.title} ${track.artist}")
                val search = http.getJson(
                    "https://pipedapi.kavin.rocks/search?q=$q&filter=videos", ttlMs = 0, timeoutMs = 3000,
                )
                val first = search.arr("items")?.firstOrNull()?.asObj()
                val u = first?.str("url")
                if (u != null) {
                    videoId = Regex("[?&]v=([A-Za-z0-9_-]{11})").find(u)?.groupValues?.get(1)
                        ?: u.replace("/watch?v=", "")
                }
            }
            if (videoId.isNullOrEmpty()) return null

            for (base in PIPED_INSTANCES) {
                runCatching {
                    val res = http.getJson("$base/streams/$videoId", ttlMs = 0, timeoutMs = 3000)
                    val streams = res.arr("videoStreams")?.mapNotNull { it.asObj() } ?: emptyList()
                    if (streams.isNotEmpty()) {
                        val mp4 = streams.firstOrNull {
                            it.str("format") == "MPEG_4" || it.str("mimeType")?.contains("video/mp4") == true
                        } ?: streams.first()
                        val url = mp4.str("url")
                        if (url != null && url.startsWith("http")) return url
                    }
                }
            }
            null
        }.getOrNull()
    }

    /** Bare video id for a YouTube-source track, else a NewPipe search for "title artist video". */
    private suspend fun resolveVideoId(track: Track): String? {
        if (track.source == Track.SOURCE_YOUTUBE && !track.id.startsWith("saavn_")) {
            return track.id.removePrefix("yt_").takeIf { it.isNotEmpty() }
        }
        val results = youtubeEngine.search("${track.title} ${track.artist} video", limit = 2)
        return results.firstOrNull()?.id?.takeIf { it.isNotEmpty() }
    }

    private fun resolutionHeight(s: VideoStream): Int =
        s.resolution?.removeSuffix("p")?.substringBefore("60")?.trim()?.toIntOrNull()
            ?: s.resolution?.filter { it.isDigit() }?.toIntOrNull()
            ?: Int.MAX_VALUE

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private companion object {
        val PIPED_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.privacydev.net",
            "https://pipedapi.tokhmi.xyz",
        )
    }
}
