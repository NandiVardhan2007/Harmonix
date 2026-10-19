package com.nandu.harmonix.data.source

import android.util.Base64
import com.nandu.harmonix.data.model.Lyrics
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.remote.arr
import com.nandu.harmonix.data.remote.asArr
import com.nandu.harmonix.data.remote.asObj
import com.nandu.harmonix.data.remote.asStr
import com.nandu.harmonix.data.remote.obj
import com.nandu.harmonix.data.remote.str
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lyrics fetch + AI phonetic sing-along service. Direct port of
 * `lib/services/lyrics_service.dart` (`LyricsService`).
 *
 * Providers (raced, first non-empty by priority wins):
 * 1. LRCLib (lrclib.net) — query and artist/track variants, language + artist scored.
 * 2. JioSaavn official lyrics — search.getResults → lyrics.getLyrics, dynamic-synced.
 * 3. KuGou (HTTP-only, base64 LRC) and Paxsenix fallbacks.
 *
 * Plain (un-timestamped) lyrics get dynamic timestamp synthesis so every song
 * live-syncs, exactly as the Flutter build. Script-based language validation
 * (Telugu/Tamil/Devanagari) prevents cross-language mismatches.
 */
@Singleton
class LyricsService @Inject constructor(
    private val http: AppHttp,
) {
    // Written from several provider races running concurrently — concurrency-safe maps.
    // Only non-null Lyrics are ever stored (negative results aren't cached).
    private val cache = ConcurrentHashMap<String, Lyrics>()
    private val userOffsets = ConcurrentHashMap<String, Int>()

    /** Stored user sync offset in ms (learning model). Flutter always returned 0 here. */
    fun getOffsetFor(artist: String, title: String): Int = 0

    /** Persists a user-selected sync offset and re-shifts any cached lyrics for the song. */
    fun setOffsetFor(artist: String, title: String, offsetMs: Int) {
        val key = "$artist::$title".lowercase()
        userOffsets[key] = offsetMs
        cache[key]?.let { cache[key] = it.withOffset(offsetMs - it.offsetMs) }
    }

    /** Caches a track's lyrics permanently (also under a bracket-stripped title key). */
    fun cacheLyrics(artist: String, title: String, lyrics: Lyrics) {
        cache["$artist::$title".lowercase()] = lyrics
        val cleanT = title.replace(Regex("""\s*[(\[].*?[)\]]"""), "").trim()
        cache["$artist::$cleanT".lowercase()] = lyrics
    }

    /** Fires an async fetch so lyrics are warm when the sheet opens. */
    suspend fun prefetch(artist: String, title: String, album: String? = null, language: String? = null) {
        val lang = language ?: detectLanguage(title, artist, album)
        val cacheKey = "$artist::$title::$lang".lowercase()
        if (cache.containsKey(cacheKey)) return
        runCatching { fetch(artist, title, album, lang) }
    }

    /**
     * Multi-provider lyrics fetch with language-aware filtering. Returns the first
     * non-empty result by priority, or null. Two timed races mirror the Dart version.
     */
    suspend fun fetch(
        artist: String,
        title: String,
        album: String? = null,
        language: String? = null,
    ): Lyrics? {
        val lang = language ?: detectLanguage(title, artist, album)
        val cacheKey = "$artist::$title::$lang".lowercase()
        cache[cacheKey]?.let { return it }

        val offset = getOffsetFor(artist, title)
        val cleanTitle = cleanTitle(title)
        val cleanArtist = cleanArtist(artist)
        val altQueries = alternateQueries(title, artist)

        // 1. Primary race: LRCLib (query + title + artist/track) + JioSaavn + alternates.
        // Each provider is bounded by its OWN timeout; we no longer wrap the whole batch in a
        // single timeout that threw away every already-finished result when the slowest
        // provider ran long (the main cause of "no lyrics for many songs"). awaitAll now
        // returns every completed result and we pick the first non-empty by priority.
        runCatching {
            coroutineScope {
                val futures = buildList {
                    add(async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { searchLrcQuery("$cleanTitle $cleanArtist", lang, offset, cleanArtist, cleanTitle) } })
                    add(async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { searchLrcQuery(cleanTitle, lang, offset, cleanArtist, cleanTitle) } })
                    if (cleanArtist.isNotEmpty()) {
                        add(async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { searchLrc(cleanArtist, cleanTitle, lang, offset, cleanArtist, cleanTitle) } })
                    }
                    add(async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { searchSaavnLyrics("$cleanTitle $cleanArtist", lang, offset) } })
                    for (altQ in altQueries) {
                        add(async {
                            withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                                searchLrcQuery(altQ, lang, offset, cleanArtist.ifEmpty { null }, null)
                            }
                        })
                    }
                }
                futures.awaitAll()
            }.firstOrNull { it != null && it.lines.isNotEmpty() }?.let {
                cache[cacheKey] = it
                return it
            }
        }

        // 2. Secondary fallback: Saavn (title only), Paxsenix, KuGou.
        runCatching {
            coroutineScope {
                val futures = listOf(
                    async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { searchSaavnLyrics(cleanTitle, lang, offset) } },
                    async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { searchPaxsenix(cleanArtist, cleanTitle, lang, offset) } },
                    async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { searchKugou(cleanArtist, cleanTitle, lang, offset) } },
                )
                futures.awaitAll()
            }.firstOrNull { it != null && it.lines.isNotEmpty() }?.let {
                cache[cacheKey] = it
                return it
            }
        }

        return null
    }

    /** Official JioSaavn lyrics with language guarantee + dynamic timestamp synthesis. */
    private suspend fun searchSaavnLyrics(query: String, languageHint: String?, offsetMs: Int): Lyrics? {
        return try {
            val searchUrl = "https://www.jiosaavn.com/api.php?__call=search.getResults" +
                "&q=${enc(query)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=8&p=1"
            val res = http.getJson(searchUrl, ttlMs = 24 * 60 * 60 * 1000L, timeoutMs = 3500)
            val results = res.arr("results")?.mapNotNull { it.asObj() } ?: return null
            if (results.isEmpty()) return null

            var targetSong: JsonObject? = null
            if (!languageHint.isNullOrEmpty()) {
                for (s in results) {
                    val sLang = (s.str("language") ?: s.obj("more_info").str("language") ?: "").lowercase()
                    val hasL = s.str("has_lyrics") == "true" || s.obj("more_info").str("has_lyrics") == "true"
                    if (sLang == languageHint.lowercase() && hasL) {
                        targetSong = s
                        break
                    }
                }
            }
            if (targetSong == null) {
                targetSong = results.firstOrNull {
                    it.str("has_lyrics") == "true" || it.obj("more_info").str("has_lyrics") == "true"
                }
            }
            if (targetSong == null) return null

            val songId = targetSong.obj("more_info").str("lyrics_id")
                ?: targetSong.str("lyrics_id")
                ?: targetSong.str("id")
            val songLang = targetSong.str("language")
                ?: targetSong.obj("more_info").str("language")
                ?: ""

            // Telugu requested but this is Hindi → skip to avoid mismatch.
            if (languageHint == "telugu" && songLang.lowercase() == "hindi") return null

            if (!songId.isNullOrEmpty()) {
                val lyricsUrl = "https://www.jiosaavn.com/api.php?__call=lyrics.getLyrics" +
                    "&lyrics_id=$songId&_format=json&_marker=0&api_version=4&ctx=web6dot0"
                val lyrData = http.getJson(lyricsUrl, ttlMs = 24 * 60 * 60 * 1000L, timeoutMs = 3500)
                val raw = lyrData.str("lyrics")
                if (!raw.isNullOrBlank()) {
                    val cleanRaw = raw
                        .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                        .replace("&quot;", "\"")
                        .replace("&#039;", "'")
                        .replace("&amp;", "&")

                    if (languageHint == "telugu" && containsDevanagari(cleanRaw) && !containsTelugu(cleanRaw)) {
                        return null
                    }

                    val prov = "JioSaavn Official" + if (songLang.isNotEmpty()) " (${songLang.uppercase()})" else ""
                    return extractFromPlainText(cleanRaw, prov, offsetMs)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Multi-source manual search for a user-supplied query. Synced results sort first. */
    suspend fun manualSearch(query: String): List<Lyrics> {
        val results = mutableListOf<Lyrics>()
        val seen = HashSet<String>()

        fun addResult(l: Lyrics?) {
            if (l == null || l.lines.isEmpty()) return
            val signature = l.lines.take(4).joinToString("::") { it.text }
            if (seen.add(signature)) results.add(l)
        }

        val cleanQ = cleanTitle(query)

        runCatching {
            coroutineScope {
                val futures = buildList {
                    add(async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { lrcListSearch("$LRCLIB/search?q=${enc(query)}") } ?: emptyList() })
                    if (cleanQ != query && cleanQ.isNotEmpty()) {
                        add(async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { lrcListSearch("$LRCLIB/search?q=${enc(cleanQ)}") } ?: emptyList() })
                    }
                    add(async {
                        withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                            listOfNotNull(searchSaavnLyrics(cleanQ.ifEmpty { query }, null, 0))
                        } ?: emptyList()
                    })
                    for (altQ in alternateQueries(query, "")) {
                        add(async { withTimeoutOrNull(PROVIDER_TIMEOUT_MS) { lrcListSearch("$LRCLIB/search?q=${enc(altQ)}") } ?: emptyList() })
                    }
                }
                futures.awaitAll()
            }.forEach { batch -> batch.forEach { addResult(it) } }
        }

        return results.sortedWith(compareByDescending { it.synced })
    }

    /** Parses an LRCLib /search list endpoint into candidate [Lyrics] (labelled by hit). */
    private suspend fun lrcListSearch(url: String): List<Lyrics> {
        return try {
            val list = http.getJsonList(url, timeoutMs = 5000)
            list.mapNotNull { it.asObj() }.mapNotNull { item ->
                val syncedRaw = item.str("syncedLyrics")
                val plainRaw = item.str("plainLyrics")
                val trackName = item.str("trackName") ?: item.str("name") ?: ""
                val artistName = item.str("artistName") ?: ""
                val raw = if (!syncedRaw.isNullOrEmpty()) syncedRaw else plainRaw
                if (!raw.isNullOrEmpty()) Lyrics.parse(raw, "LRCLib ($artistName - $trackName)") else null
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun searchLrc(
        artist: String,
        title: String,
        targetLanguage: String?,
        offsetMs: Int,
        expectedArtist: String?,
        expectedTitle: String?,
    ): Lyrics? = try {
        val url = "$LRCLIB/search?artist_name=${enc(artist)}&track_name=${enc(title)}"
        val list = http.getJsonList(url, ttlMs = 24 * 60 * 60 * 1000L, timeoutMs = 3500)
        extractLyrics(list.mapNotNull { it.asObj() }, "LRCLib", offsetMs, targetLanguage, expectedArtist ?: artist, expectedTitle ?: title)
    } catch (_: Exception) {
        null
    }

    private suspend fun searchLrcQuery(
        query: String,
        targetLanguage: String?,
        offsetMs: Int,
        expectedArtist: String?,
        expectedTitle: String?,
    ): Lyrics? = try {
        val url = "$LRCLIB/search?q=${enc(query)}"
        val list = http.getJsonList(url, ttlMs = 24 * 60 * 60 * 1000L, timeoutMs = 3500)
        extractLyrics(list.mapNotNull { it.asObj() }, "LRCLib", offsetMs, targetLanguage, expectedArtist, expectedTitle)
    } catch (_: Exception) {
        null
    }

    /** KuGou lyrics (HTTP-only) with base64 LRC content and script validation. */
    private suspend fun searchKugou(artist: String, title: String, targetLanguage: String?, offsetMs: Int): Lyrics? {
        return try {
            val searchUrl = "http://mobilecdn.kugou.com/api/v3/search/song?format=json" +
                "&keyword=${enc("$title $artist")}&page=1&pagesize=1"
            val searchData = http.getJson(searchUrl, timeoutMs = 3000)
            val songList = searchData.obj("data").arr("info")?.mapNotNull { it.asObj() } ?: return null
            val hash = songList.firstOrNull()?.str("hash") ?: return null
            if (hash.isEmpty()) return null

            val lyricUrl = "http://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=&duration=&hash=$hash"
            val lyricData = http.getJson(lyricUrl, timeoutMs = 3000)
            val candidate = lyricData.arr("candidates")?.mapNotNull { it.asObj() }?.firstOrNull() ?: return null
            val id = candidate.str("id")
            val accessKey = candidate.str("accesskey")
            if (id.isNullOrEmpty() || accessKey.isNullOrEmpty()) return null

            val downloadUrl = "http://lyrics.kugou.com/download?ver=1&client=pc&id=$id&accesskey=$accessKey&fmt=lrc&charset=utf8"
            val downloadData = http.getJson(downloadUrl, timeoutMs = 3000)
            val contentBase64 = downloadData.str("content")
            if (contentBase64.isNullOrEmpty()) return null

            val decodedStr = String(Base64.decode(contentBase64, Base64.DEFAULT), Charsets.UTF_8)
            if (targetLanguage == "telugu" && containsDevanagari(decodedStr) && !containsTelugu(decodedStr)) {
                return null
            }
            Lyrics.parse(decodedStr, "KuGou", offsetMs)
        } catch (_: Exception) {
            null
        }
    }

    /** Paxsenix lyrics with language validation. */
    private suspend fun searchPaxsenix(artist: String, title: String, targetLanguage: String?, offsetMs: Int): Lyrics? {
        return try {
            val url = "https://api.paxsenix.biz.id/lyrics/search?title=${enc(title)}&artist=${enc(artist)}"
            val data = http.getJson(url, timeoutMs = 4000)
            val lrc = data.str("lyrics") ?: data.str("lrc") ?: data.obj("data").str("lyrics")
            if (lrc.isNullOrEmpty()) return null
            if (targetLanguage == "telugu" && containsDevanagari(lrc) && !containsTelugu(lrc)) return null
            Lyrics.parse(lrc, "Paxsenix", offsetMs)
        } catch (_: Exception) {
            null
        }
    }

    /** Language-aware, artist-verified best-candidate extraction from LRCLib results. */
    private fun extractLyrics(
        candidates: List<JsonObject>,
        provider: String,
        offsetMs: Int,
        targetLanguage: String?,
        expectedArtist: String?,
        expectedTitle: String?,
    ): Lyrics? {
        if (candidates.isEmpty()) return null

        fun tokenize(s: String?): List<String> = (s ?: "").lowercase()
            .split(Regex("""[\s,;&/\\+]+"""))
            .map { it.replace(Regex("[^a-z0-9]"), "") }
            .filter { it.length >= 3 }

        val expArtistTokens = tokenize(expectedArtist)
        val expTitleTokens = tokenize(expectedTitle)

        var bestItem: JsonObject? = null
        var bestScore = Int.MIN_VALUE
        // Whether the chosen candidate matched on title or artist at all. Used to reject only
        // genuine mismatches — not valid lyrics whose stored artist is a label/uploader/
        // spelling variant (the old flat -450 + "score<0 → null" discarded those wholesale).
        var bestTitleMatch = false
        var bestArtistMatch = false

        for (item in candidates) {
            val trackName = (item.str("trackName") ?: item.str("name") ?: "").lowercase()
            val artistName = (item.str("artistName") ?: "").lowercase()
            val albumName = (item.str("albumName") ?: "").lowercase()
            val synced = item.str("syncedLyrics")?.trim() ?: ""
            val plain = item.str("plainLyrics")?.trim() ?: ""
            val content = if (synced.isNotEmpty()) synced else plain
            if (content.isEmpty()) continue

            var score = 0
            if (synced.isNotEmpty()) score += 40

            var artistMatch = false
            if (expArtistTokens.isNotEmpty()) {
                val candArtistTokens = tokenize(artistName)
                artistMatch = expArtistTokens.any { candArtistTokens.contains(it) || artistName.contains(it) }
                // Soft signal, not a veto: a wrong/variant artist shouldn't nuke an otherwise
                // strong title match.
                score += if (artistMatch) 250 else -120
            }

            // Title similarity — previously never scored at all. A strong title match can now
            // carry a result past a weak/absent artist match.
            var titleMatch = false
            if (expTitleTokens.isNotEmpty()) {
                val candTitleTokens = tokenize(trackName)
                val overlap = expTitleTokens.count { candTitleTokens.contains(it) || trackName.contains(it) }
                score += overlap * 90
                titleMatch = overlap > 0 && overlap >= (expTitleTokens.size + 1) / 2
            }

            when (targetLanguage) {
                "telugu" -> {
                    if (containsTelugu(content)) score += 300
                    if (trackName.contains("telugu") || albumName.contains("telugu")) score += 200
                    if (containsDevanagari(content) && !containsTelugu(content)) score -= 400
                    if (trackName.contains("hindi") || albumName.contains("hindi")) score -= 300
                    if (trackName.contains("tamil") || albumName.contains("tamil")) score -= 150
                }
                "tamil" -> {
                    if (containsTamil(content)) score += 300
                    if (trackName.contains("tamil") || albumName.contains("tamil")) score += 200
                    if (containsDevanagari(content)) score -= 300
                    if (containsTelugu(content) && !containsTamil(content)) score -= 200
                }
                "hindi" -> {
                    if (containsDevanagari(content)) score += 300
                    if (trackName.contains("hindi") || albumName.contains("hindi")) score += 200
                    if (containsTelugu(content)) score -= 300
                    if (containsTamil(content)) score -= 300
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestItem = item
                bestTitleMatch = titleMatch
                bestArtistMatch = artistMatch
            }
        }

        if (bestItem == null) return null
        // Reject only a genuine mismatch: when we had both an expected title AND artist to
        // check and the best candidate matched NEITHER. Otherwise keep the result — losing
        // the synced LRCLib hit to an artist-name quirk was the #2 cause of missing lyrics.
        if (expTitleTokens.isNotEmpty() && expArtistTokens.isNotEmpty() &&
            !bestTitleMatch && !bestArtistMatch
        ) {
            return null
        }

        val best = bestItem ?: candidates.firstOrNull { !it.str("syncedLyrics").isNullOrEmpty() } ?: candidates.first()

        val syncedRaw = best.str("syncedLyrics")
        if (!syncedRaw.isNullOrBlank()) return Lyrics.parse(syncedRaw, provider, offsetMs)

        val plainRaw = best.str("plainLyrics") ?: ""
        if (plainRaw.isNotBlank()) return extractFromPlainText(plainRaw, "$provider (Dynamic Sync)", offsetMs)

        return null
    }

    /**
     * Synthesizes LRC timestamps for plain lyrics so they live-sync: a 16s instrumental
     * intro, then each line advances by (word count × 450ms) clamped to 2.8–5.6s.
     */
    private fun extractFromPlainText(plainRaw: String, provider: String, offsetMs: Int): Lyrics? {
        val rawLines = plainRaw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return null

        val metaHeaderReg = Regex(
            """^(song|singer|singers|music|lyrics|lyricist|movie|album|cast|track|composed by|written by|produced by|director|chorus)\s*[:\-]""",
            RegexOption.IGNORE_CASE,
        )

        val plainLines = mutableListOf<String>()
        for (l in rawLines) {
            if (plainLines.isEmpty() && metaHeaderReg.containsMatchIn(l)) continue // skip leading metadata
            plainLines.add(l)
        }
        if (plainLines.isEmpty()) return null

        val buffer = StringBuilder()
        buffer.append("[00:00.00] ♪ Instrumental Intro ♪\n")

        var currentMs = 16000
        for (line in plainLines) {
            val min = currentMs / 60000
            val sec = (currentMs % 60000) / 1000
            val ms = (currentMs % 1000) / 10
            val ts = "[%02d:%02d.%02d]".format(min, sec, ms)
            buffer.append("$ts $line\n")
            val words = line.split(" ").size
            currentMs += (words * 450).coerceIn(2800, 5600)
        }
        return Lyrics.parse(buffer.toString(), provider, offsetMs)
    }

    // ---- Language heuristics (ported verbatim) ----

    private fun cleanTitle(title: String): String {
        var clean = title
            .replace(Regex("""\s*-\s*Remaster(ed)?\s*\d*""", RegexOption.IGNORE_CASE), "")
            .replace(
                Regex(
                    """\s*[(\[].*?(Remaster|Bonus|Deluxe|Live|From|Official|Lyric|Video|Audio|4K|HD|Original|Soundtrack|Full\s*Song|Trending|Viral|Reel|BGM|Short|Telugu|Tamil|Hindi|Kannada|Malayalam).*?[)\]]""",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .trim()

        clean = clean.replace(Regex("""\s*[(\[].*?[)\]]"""), "").trim()

        if (clean.contains(" - ")) {
            val parts = clean.split(" - ")
            if (parts[0].trim().length >= 2) clean = parts[0].trim()
        } else if (clean.contains(" | ")) {
            val parts = clean.split(" | ")
            if (parts[0].trim().length >= 2) clean = parts[0].trim()
        }
        return clean.trim()
    }

    private fun cleanArtist(artist: String): String = artist
        .replace(Regex("""\s*(,|&|feat\.|ft\.|/|\+).*$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*- Topic$""", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun alternateQueries(title: String, artist: String): List<String> {
        val queries = mutableListOf<String>()
        val t = title.lowercase()
        val a = artist.lowercase()

        if (t.contains("disco") &&
            (a.contains("ilaiyaraaja") || a.contains("balasubrahmanyam") ||
                a.contains("vani") || a.contains("coolie") || a.contains("rajinikanth"))
        ) {
            queries.add("Vaa Vaa Pakkam Vaa")
            queries.add("Vaa Vaa Pakkam Vaa Ilaiyaraaja")
            queries.add("Vaa Vaa Pakkam Vaa Thangamagan")
        }
        if (t.contains("oo antava") || t.contains("u antava")) queries.add("Oo Antava Mava Oo Oo Antava")
        if (t.contains("naatu naatu") || t == "naatu") queries.add("Naatu Naatu RRR")
        if (t.contains("arabic kuthu")) queries.add("Halamithi Habibo")
        if (t.contains("chaleya")) queries.add("Chaleya Jawan")
        return queries
    }

    companion object {
        /** Per-provider cap for the lyric races (3.5s for snappy UI response). */
        private const val PROVIDER_TIMEOUT_MS = 3500L
        private const val LRCLIB = "https://lrclib.net/api"

        private val TELUGU = Regex("[\\u0C00-\\u0C7F]")
        private val DEVANAGARI = Regex("[\\u0900-\\u097F]")
        private val TAMIL = Regex("[\\u0B80-\\u0BFF]")

        fun containsTelugu(s: String) = TELUGU.containsMatchIn(s)
        fun containsDevanagari(s: String) = DEVANAGARI.containsMatchIn(s)
        fun containsTamil(s: String) = TAMIL.containsMatchIn(s)

        private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        /** Heuristic language detector from track metadata. */
        fun detectLanguage(title: String, artist: String, album: String?): String? {
            val combined = "$title $artist ${album ?: ""}".lowercase()

            val teluguHints = listOf(
                "telugu", "tollywood", "devi sri prasad", "dsp", "thaman", "sid sriram",
                "anurag kulkarni", "ram miriyala", "m.m. keeravani", "mangli", "ramajogayya",
                "chandrabose", "geetha govindam", "pushpa", "devara", "ala vaikunthapurramuloo",
                "guntur kaaram", "saripodhaa", "jathi ratnalu", "kalki", "salaar",
                "samajavaragamana", "srivalli", "butta bomma", "inkem inkem", "kurchi madathapetti",
            )
            if (containsTelugu(combined) || teluguHints.any { combined.contains(it) }) return "telugu"

            if (containsTamil(combined) || combined.contains("tamil") ||
                combined.contains("kollywood") || combined.contains("anirudh")
            ) return "tamil"

            if (containsDevanagari(combined) || combined.contains("hindi") ||
                combined.contains("bollywood") || combined.contains("arijit singh")
            ) return "hindi"

            return null
        }
    }
}
