package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.remote.arr
import com.nandu.harmonix.data.remote.asArr
import com.nandu.harmonix.data.remote.asStr
import com.nandu.harmonix.data.remote.obj
import com.nandu.harmonix.data.remote.str
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * HD artwork + metadata enrichment. Direct port of `ArtworkEnricherService`
 * (`artwork_enricher_service.dart`). Given a title/artist it races four public
 * catalogues — JioSaavn search → iTunes → Deezer → JioSaavn autocomplete — and returns
 * the first HD cover whose candidate passes [isMatch] (strict fuzzy verification so a
 * wrong cover is never attached). Results (incl. misses) are memo-cached per
 * "<cleanArtist>::<cleanTitle>".
 */
@Singleton
class ArtworkEnricher @Inject constructor(
    private val http: AppHttp,
) {
    private val cache = ConcurrentHashMap<String, String>()
    private val misses = ConcurrentHashMap.newKeySet<String>()

    /**
     * HD cover URL for a song, or null. The four catalogues are queried CONCURRENTLY and
     * the first non-null result is picked in preference order (JioSaavn → iTunes → Deezer
     * → JioSaavn autocomplete), so total latency is one slow request, not the sum of four.
     * JioSaavn stays first because it has the best Telugu/Tamil/Bollywood coverage.
     */
    suspend fun fetchArtwork(title: String, artist: String): String? {
        val cleanTitle = cleanSongTitle(title)
        val cleanArtist = cleanArtistName(artist)
        val cacheKey = "$cleanArtist::$cleanTitle".lowercase()
        cache[cacheKey]?.let { return it }
        if (misses.contains(cacheKey)) return null

        val query = if (cleanArtist.isNotEmpty() && !cleanArtist.equals("unknown", true)) {
            "$cleanTitle $cleanArtist"
        } else {
            cleanTitle
        }
        val q = enc(query)

        val result = coroutineScope {
            val jio = async { runCatching { fromJioSaavn(q, cleanTitle, cleanArtist) }.getOrNull() }
            val itunes = async { runCatching { fromItunes(q, cleanTitle, cleanArtist) }.getOrNull() }
            val deezer = async { runCatching { fromDeezer(q, cleanTitle, cleanArtist) }.getOrNull() }
            val auto = async { runCatching { fromJioAutocomplete(q, cleanTitle, cleanArtist) }.getOrNull() }
            val jioRes = jio.await()
            if (jioRes != null) return@coroutineScope jioRes
            itunes.await() ?: deezer.await() ?: auto.await()
        }

        if (result != null) cache[cacheKey] = result else misses.add(cacheKey)
        return result
    }

    private suspend fun fromJioSaavn(q: String, cleanTitle: String, cleanArtist: String): String? {
        val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&q=$q" +
            "&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=6&p=1"
        val res = http.getJson(url, ttlMs = 24 * 60 * 60 * 1000L, timeoutMs = 2500)
        for (r in res.arr("results").orEmpty()) {
            val cTitle = r.str("title") ?: r.str("name") ?: ""
            val cArtist = r.str("subtitle") ?: r.obj("more_info").str("music") ?: ""
            if (isMatch(cTitle, cArtist, cleanTitle, cleanArtist)) {
                val img = r.str("image")
                if (!img.isNullOrEmpty() && !img.contains("default_song")) {
                    return img.replace("150x150", "500x500").replace("50x50", "500x500")
                }
            }
        }
        return null
    }

    private suspend fun fromItunes(q: String, cleanTitle: String, cleanArtist: String): String? {
        val url = "https://itunes.apple.com/search?term=$q&entity=song&limit=5"
        val json = http.getJson(url, ttlMs = 24 * 60 * 60 * 1000L, timeoutMs = 2000)
        for (item in json.arr("results").orEmpty()) {
            val cTitle = item.str("trackName") ?: ""
            val cArtist = item.str("artistName") ?: ""
            if (isMatch(cTitle, cArtist, cleanTitle, cleanArtist)) {
                val rawArt = item.str("artworkUrl100")
                if (!rawArt.isNullOrEmpty()) return rawArt.replace("100x100bb", "600x600bb")
            }
        }
        return null
    }

    private suspend fun fromDeezer(q: String, cleanTitle: String, cleanArtist: String): String? {
        val url = "https://api.deezer.com/search?q=$q&limit=5"
        val json = http.getJson(url, ttlMs = 24 * 60 * 60 * 1000L, timeoutMs = 2000)
        for (item in json.arr("data").orEmpty()) {
            val cTitle = item.str("title") ?: ""
            val cArtist = item.obj("artist").str("name") ?: ""
            if (isMatch(cTitle, cArtist, cleanTitle, cleanArtist)) {
                val album = item.obj("album")
                val cover = album.str("cover_xl") ?: album.str("cover_big") ?: album.str("cover_medium")
                if (!cover.isNullOrEmpty()) return cover
            }
        }
        return null
    }

    private suspend fun fromJioAutocomplete(q: String, cleanTitle: String, cleanArtist: String): String? {
        val url = "https://www.jiosaavn.com/api.php?__call=autocomplete.get&_format=json" +
            "&_marker=0&cc=in&includeMetaTags=1&query=$q"
        val body = http.getText(
            url,
            timeoutMs = 2000,
            headers = mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
            ),
        )
        val decoded = http.json.parseToJsonElement(body)
        for (song in decoded.obj("songs")?.get("data").asArr()) {
            val cTitle = song.str("title") ?: ""
            val cArtist = song.str("description") ?: ""
            if (isMatch(cTitle, cArtist, cleanTitle, cleanArtist)) {
                val image = song.str("image")
                if (!image.isNullOrEmpty() && !image.contains("default_song")) {
                    return image.replace("50x50", "500x500").replace("150x150", "500x500")
                }
            }
        }
        return null
    }

    /** Returns a copy of [track] with artwork filled if it was empty. Ports `enrichTrack`. */
    suspend fun enrichTrack(track: Track): Track {
        if (!track.imageUrl.isNullOrEmpty()) return track
        val art = fetchArtwork(track.title, track.artist)
        return if (!art.isNullOrEmpty()) track.copy(imageUrl = art) else track
    }

    /** Strict candidate↔target similarity. Ports `_isMatch`. */
    private fun isMatch(candTitle: String, candArtist: String, targetTitle: String, targetArtist: String): Boolean {
        val cT = cleanSongTitle(candTitle).lowercase()
        val tT = targetTitle.lowercase()
        if (cT.isEmpty() || tT.isEmpty()) return false
        if (cT == tT || cT.contains(tT) || tT.contains(cT)) return true

        val cTokens = cT.split(WS).filter { it.length > 2 }.toSet()
        val tTokens = tT.split(WS).filter { it.length > 2 }.toSet()
        if (tTokens.isNotEmpty() && cTokens.isNotEmpty()) {
            val intersection = tTokens.intersect(cTokens)
            if (intersection.size >= Math.ceil(tTokens.size * 0.5).toInt()) return true
        }

        val cA = cleanArtistName(candArtist).lowercase()
        val tA = targetArtist.lowercase()
        if (tA.isNotEmpty() && tA != "unknown" && cA.isNotEmpty()) {
            val cArt = cA.split(WS_COMMA).filter { it.length > 2 }.toSet()
            val tArt = tA.split(WS_COMMA).filter { it.length > 2 }.toSet()
            if (tArt.intersect(cArt).isNotEmpty() && tTokens.intersect(cTokens).isNotEmpty()) return true
        }
        return false
    }

    private fun cleanSongTitle(title: String): String {
        var s = title
        for (re in TITLE_STRIP) s = s.replace(re, "")
        return s.replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&").trim()
    }

    private fun cleanArtistName(artist: String): String {
        var s = artist.replace(ARTIST_TAIL, "").replace(TOPIC_TAIL, "")
        return s.replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&").trim()
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private companion object {
        val WS = Regex("\\s+")
        val WS_COMMA = Regex("[\\s,]+")
        val ARTIST_TAIL = Regex("\\s*(,|&|feat\\.|ft\\.).*$", RegexOption.IGNORE_CASE)
        val TOPIC_TAIL = Regex("\\s*- Topic$", RegexOption.IGNORE_CASE)
        val TITLE_STRIP = listOf(
            Regex("\\s*-\\s*Remaster(ed)?\\s*\\d*", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Official\\s+Music\\s+Video[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Remaster(ed)?.*?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Bonus\\s+Track[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Deluxe.*?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Live.*?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]From \".*?\"[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Official.*?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Lyric.*?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Video.*?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Audio.*?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\.(mp3|m4a|flac|wav|aac|ogg|opus|wma)$", RegexOption.IGNORE_CASE),
        )
    }
}
