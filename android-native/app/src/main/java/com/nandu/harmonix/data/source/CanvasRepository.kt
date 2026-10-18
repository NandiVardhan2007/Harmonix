package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.remote.arr
import com.nandu.harmonix.data.remote.asObj
import com.nandu.harmonix.data.remote.obj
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
            fetchTidalCanvas(track)?.let { cache[key] = it; return@withContext it }
            fetchYouTubeVideoStream(track)?.let { cache[key] = it; return@withContext it }
            cache[key] = ""
            null
        } catch (_: Exception) {
            null
        } finally {
            inFlight.remove(key)
        }
    }

    private suspend fun fetchTidalCanvas(track: Track): String? {
        return runCatching {
            val title = normalizeCanvasSongTitle(track.title)
            val artist = normalizeCanvasArtistName(track.artist)
            val query = if (!track.album.isNullOrBlank() && !track.album.equals("YouTube Music", true) && !track.album.equals("Unknown Album", true)) {
                enc("${track.album} $artist $title")
            } else {
                enc("$title $artist")
            }
            val headers = mapOf("X-Tidal-Token" to TIDAL_TOKEN)
            val countryCode = java.util.Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"

            // 1. Search TRACKS on Tidal
            val tracksUrl = "https://api.tidal.com/v1/search?query=$query&types=TRACKS&limit=5&countryCode=$countryCode"
            val text = http.getText(tracksUrl, timeoutMs = 3500, headers = headers)
            val json = http.json.parseToJsonElement(text).asObj()
            val tracks = json.obj("tracks")?.arr("items")?.mapNotNull { it.asObj() } ?: emptyList()

            for (t in tracks) {
                val album = t.obj("album")
                val videoCover = album.str("videoCover") ?: t.str("videoCover")
                if (!videoCover.isNullOrBlank()) {
                    val url = formatTidalVideoUrl(videoCover)
                    if (url != null) {
                        android.util.Log.d("HarmonixCanvas", "Found Tidal track canvas: $url")
                        return url
                    }
                }
            }

            // 2. Search ALBUMS on Tidal as secondary fallback
            val albumsUrl = "https://api.tidal.com/v1/search?query=$query&types=ALBUMS&limit=5&countryCode=$countryCode"
            val albumText = http.getText(albumsUrl, timeoutMs = 3500, headers = headers)
            val albumJson = http.json.parseToJsonElement(albumText).asObj()
            val albums = albumJson.obj("albums")?.arr("items")?.mapNotNull { it.asObj() } ?: emptyList()

            for (a in albums) {
                val videoCover = a.str("videoCover")
                if (!videoCover.isNullOrBlank()) {
                    val url = formatTidalVideoUrl(videoCover)
                    if (url != null) {
                        android.util.Log.d("HarmonixCanvas", "Found Tidal album canvas: $url")
                        return url
                    }
                }
            }
            null
        }.onFailure {
            android.util.Log.w("HarmonixCanvas", "Tidal canvas fetch failed: ${it.message}")
        }.getOrNull()
    }

    private fun formatTidalVideoUrl(videoCover: String): String? {
        val parts = videoCover.split("-")
        if (parts.size != 5) return null
        return "https://resources.tidal.com/videos/${parts[0]}/${parts[1]}/${parts[2]}/${parts[3]}/${parts[4]}/1280x1280.mp4"
    }

    private fun normalizeCanvasSongTitle(raw: String): String {
        val stripped = raw
            .replace(Regex("\\s*\\[[^]]*]"), "")
            .replace(Regex("\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.trim('-').replace(Regex("\\s+"), " ").trim()
    }

    private fun normalizeCanvasArtistName(raw: String): String {
        return raw.split(
            Regex("(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)", RegexOption.IGNORE_CASE),
            limit = 2,
        ).firstOrNull()?.trim().orEmpty()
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
                val url = best.content?.takeIf { it.startsWith("http") }
                if (url != null) {
                    android.util.Log.d("HarmonixCanvas", "Found YouTube video canvas: $url")
                    return url
                }
            }
            val streamUrl = info.videoStreams.firstOrNull { it.isUrl }?.content?.takeIf { it.startsWith("http") }
            if (streamUrl != null) {
                android.util.Log.d("HarmonixCanvas", "Found YouTube video fallback: $streamUrl")
            }
            streamUrl
        }.onFailure {
            android.util.Log.w("HarmonixCanvas", "YouTube canvas stream failed: ${it.message}")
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

    @Suppress("DEPRECATION")
    private fun resolutionHeight(s: VideoStream): Int =
        s.resolution?.removeSuffix("p")?.substringBefore("60")?.trim()?.toIntOrNull()
            ?: s.resolution?.filter { it.isDigit() }?.toIntOrNull()
            ?: Int.MAX_VALUE

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private companion object {
        const val TIDAL_TOKEN = "vNVdglQOjFJJGG2U"
    }
}
