package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.MovieAlbum
import com.nandu.harmonix.data.model.OnlinePlaylist
import com.nandu.harmonix.data.model.OnlinePlaylistDetails
import com.nandu.harmonix.data.model.PodcastEpisode
import com.nandu.harmonix.data.model.PodcastShow
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.remote.arr
import com.nandu.harmonix.data.remote.asArr
import com.nandu.harmonix.data.remote.asObj
import com.nandu.harmonix.data.remote.asStr
import com.nandu.harmonix.data.remote.obj
import com.nandu.harmonix.data.remote.str
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * JioSaavn source — the primary backend. Ported from `SaavnSource` in
 * `lib/services/music_sources.dart`. Endpoints hit `www.jiosaavn.com/api.php`
 * with the shared params `_format=json&_marker=0&api_version=4&ctx=web6dot0`
 * (no auth). Stream URLs are decrypted on-device via [SaavnDes].
 *
 * The YouTube cross-source fallback is provided via [YouTubeFallback], wired in
 * Stage 4; until then it is a no-op and Saavn returns its own (possibly empty) result.
 */
@Singleton
class SaavnSource @Inject constructor(
    private val http: AppHttp,
    private val cache: MusicCache,
    private val ytFallback: YouTubeFallback,
) : MusicSource {

    override val name = "Saavn"

    /** track.id -> resolved CDN url (mirrors static `_resolvedUrlCache`). */
    // Written from toTrack/searchAlbums/getAlbumDetails during parallel async searches —
    // concurrency-safe map required.
    private val resolvedUrlCache = ConcurrentHashMap<String, String>()

    /** albumId -> consolidated album (mirrors static `_synthesizedAlbums`). */
    private val synthesizedAlbums = ConcurrentHashMap<String, MovieAlbum>()
    private val playlistDetailsCache = ConcurrentHashMap<String, OnlinePlaylistDetails>()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    override suspend fun search(query: String, limit: Int): List<Track> {
        val cacheKey = "search_${query.lowercase().trim()}_$limit"
        cache.getTracks(cacheKey)?.takeIf { it.isNotEmpty() }?.let { return it }

        try {
            val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&q=${enc(query)}" +
                "&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=$limit&p=1"
            val data = http.getJson(url, timeoutMs = 4000)
            val tracks = extractResults(data).map { toTrack(it) }
            if (tracks.isNotEmpty()) {
                cache.putTracks(cacheKey, tracks)
                return tracks
            }
        } catch (_: Exception) {
        }

        // Fast fallback to YouTube if Saavn has 0 results for a niche query.
        return try {
            val yt = ytFallback.search(query, limit)
            if (yt.isNotEmpty()) cache.putTracks(cacheKey, yt)
            yt
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Query autocomplete suggestions (song + top-query titles) from JioSaavn's
     * `autocomplete.get` endpoint — the same one [ArtworkEnricher] uses for art. Returns a
     * short, de-duplicated list of suggestion strings for the search box; never throws
     * (returns empty on any failure) since it's a non-critical enhancement.
     */
    suspend fun suggest(query: String, limit: Int = 8): List<String> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return try {
            val url = "https://www.jiosaavn.com/api.php?__call=autocomplete.get&_format=json" +
                "&_marker=0&cc=in&includeMetaTags=1&query=${enc(q)}"
            val body = http.getText(
                url,
                timeoutMs = 4000,
                headers = mapOf(
                    "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                ),
            )
            val decoded = http.json.parseToJsonElement(body)
            val out = LinkedHashSet<String>()
            // Songs, albums, and artists sections each carry a `data` array of {title}.
            for (section in listOf("songs", "albums", "artists", "topquery")) {
                for (item in decoded.obj(section)?.get("data").asArr()) {
                    item.str("title")?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
                    if (out.size >= limit) break
                }
                if (out.size >= limit) break
            }
            out.take(limit)
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun trending(limit: Int, forceRefresh: Boolean): List<Track> {
        val cal = Calendar.getInstance()
        val currentYear = cal.get(Calendar.YEAR)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val cacheKey = "trending_v4_${currentYear}_${cal.get(Calendar.DAY_OF_YEAR)}_h$hour"

        if (!forceRefresh) {
            cache.getTracks(cacheKey)?.takeIf { it.isNotEmpty() }?.let { return it }
        }

        try {
            // Fetch live official chart playlists in parallel + dynamic current-year trending searches
            val (teluguChart, indiaChart, dynamicSearch) = coroutineScope {
                val tc = async {
                    runCatching { getPlaylistDetails("1134643225", forceRefresh = forceRefresh)?.tracks.orEmpty() }.getOrDefault(emptyList())
                }
                val ic = async {
                    runCatching { getPlaylistDetails("1134548194", forceRefresh = forceRefresh)?.tracks.orEmpty() }.getOrDefault(emptyList())
                }
                val ds = async {
                    val q = "telugu latest superhit songs $currentYear"
                    runCatching { search(q, limit = 20) }.getOrDefault(emptyList())
                }
                Triple(tc.await(), ic.await(), ds.await())
            }

            val merged = ArrayList<Track>()
            val seen = HashSet<String>()

            // On forceRefresh, rotate the base list by a dynamic random offset so the home screen visibly rotates
            val offset = if (forceRefresh) (1..20).random() else 0

            val sources = listOf(teluguChart, dynamicSearch, indiaChart)
            val maxLen = sources.maxOfOrNull { it.size } ?: 0
            for (i in 0 until maxLen) {
                for (src in sources) {
                    if (src.isNotEmpty()) {
                        val idx = (i + offset) % src.size
                        val t = src[idx]
                        val key = "${t.title.lowercase()}|${t.artist.lowercase()}"
                        if (seen.add(key)) merged.add(t)
                    }
                }
            }

            if (merged.isNotEmpty()) {
                val ordered = if (forceRefresh) {
                    val (telugu, other) = merged.partition { looksTelugu(it) }
                    (telugu + other).take(limit)
                } else {
                    merged.sortedByDescending { looksTelugu(it) }.take(limit)
                }
                cache.putTracks(cacheKey, ordered, ttlMs = 45 * 60 * 1000L)
                return ordered
            }
        } catch (_: Exception) {
        }

        return search("telugu superhit songs $currentYear", limit)
    }

    /**
     * Real-time new releases and fresh hits from JioSaavn.
     * Combines official Chartbusters 2026, newest album soundtracks, and latest releases.
     */
    override suspend fun newReleases(limit: Int, forceRefresh: Boolean): List<Track> {
        val cacheKey = "saavn_new_releases_v3"
        if (!forceRefresh) {
            cache.getTracks(cacheKey)?.takeIf { it.isNotEmpty() }?.let { return it }
        }

        try {
            val ttl = if (forceRefresh) 0L else 15 * 60 * 1000L
            val (chartbusters, albumSongs, dynamicSearch) = coroutineScope {
                // 1. Official Chartbusters 2026 - Telugu (52 verified brand new 2026 songs)
                val cb = async {
                    runCatching {
                        getPlaylistDetails("1302089242", forceRefresh = forceRefresh)?.tracks.orEmpty()
                    }.getOrDefault(emptyList())
                }

                // 2. Fetch new release albums from content.getAlbums and extract their top tracks
                val als = async {
                    runCatching {
                        val url = "https://www.jiosaavn.com/api.php?__call=content.getAlbums&languages=telugu" +
                            "&_format=json&_marker=0&api_version=4&ctx=web6dot0&p=1&n=8"
                        val albumsData = http.getJson(url, ttlMs = ttl, timeoutMs = 6000)
                        val albumItems = extractResults(albumsData).take(4)
                        coroutineScope {
                            albumItems.mapNotNull { it.str("id") }.map { albumId ->
                                async {
                                    runCatching {
                                        val aUrl = "https://www.jiosaavn.com/api.php?__call=content.getAlbumDetails" +
                                            "&albumid=${enc(albumId)}&_format=json&_marker=0&api_version=4&ctx=web6dot0"
                                        val aData = http.getJson(aUrl, ttlMs = ttl, timeoutMs = 6000)
                                        val songsRaw = aData["list"] ?: aData["songs"]
                                        songsRaw.asArr().mapNotNull { it.asObj() }.mapNotNull { runCatching { toTrack(it) }.getOrNull() }
                                    }.getOrDefault(emptyList())
                                }
                            }.map { it.await() }.flatten()
                        }
                    }.getOrDefault(emptyList())
                }

                // 3. Dynamic search for latest current year songs
                val ds = async {
                    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                    runCatching { search("latest telugu songs $currentYear", limit = 20) }.getOrDefault(emptyList())
                }

                Triple(cb.await(), als.await(), ds.await())
            }

            val merged = ArrayList<Track>()
            val seen = HashSet<String>()
            val offset = if (forceRefresh) (1..15).random() else 0

            val sources = listOf(chartbusters, albumSongs, dynamicSearch)
            val maxLen = sources.maxOfOrNull { it.size } ?: 0
            for (i in 0 until maxLen) {
                for (src in sources) {
                    if (src.isNotEmpty()) {
                        val idx = (i + offset) % src.size
                        val t = src[idx]
                        val key = "${t.title.lowercase()}|${t.artist.lowercase()}"
                        if (seen.add(key)) merged.add(t)
                    }
                }
            }

            if (merged.isNotEmpty()) {
                val ordered = merged.sortedByDescending { looksTelugu(it) }.take(limit)
                cache.putTracks(cacheKey, ordered, ttlMs = 30 * 60 * 1000L)
                return ordered
            }
        } catch (_: Exception) {
        }

        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        return search("latest telugu songs $currentYear", limit)
    }

    /**
     * Heuristic "is this a Telugu track", used only to order the home feed Telugu-first.
     * True when title/artist/album carries Telugu script (Unicode U+0C00–U+0C7F) or the
     * literal word "telugu". Ordering only — never filtering — so nothing is ever hidden.
     */
    private fun looksTelugu(t: Track): Boolean {
        val hay = "${t.title} ${t.artist} ${t.album.orEmpty()}"
        if (hay.contains("telugu", ignoreCase = true)) return true
        return hay.any { it.code in 0x0C00..0x0C7F }
    }

    /** Invalidate in-memory resolved URL cache for a specific track ID. */
    fun invalidateCache(trackId: String) {
        resolvedUrlCache.remove(trackId)
    }

    override suspend fun resolve(track: Track, dataSaver: Boolean): Track {
        val targetBitrate = if (dataSaver) "96" else "320"
        val stream = track.streamUrl
        if (stream != null && stream.startsWith("http") && !stream.contains("jiotunepreview")) {
            val adjusted = SaavnDes.rewriteBitrate(stream, targetBitrate)
            resolvedUrlCache[track.id] = adjusted
            return track.copy(streamUrl = adjusted)
        }
        resolvedUrlCache[track.id]?.let {
            val adjusted = SaavnDes.rewriteBitrate(it, targetBitrate)
            return track.copy(streamUrl = adjusted)
        }

        val encUrl = track.streamUrl ?: ""

        // 0. If track has no streamUrl (e.g. from deep link/share link), resolve full metadata
        // and encrypted media URL from JioSaavn by ID or exact title+artist search.
        if (encUrl.isEmpty() || !encUrl.startsWith("http")) {
            if (track.id.isNotBlank() && !track.id.startsWith("yt_") && !track.id.startsWith("track_")) {
                getSongById(track.id)?.let { song ->
                    val resolved = resolve(song, dataSaver)
                    if (!resolved.streamUrl.isNullOrEmpty()) {
                        resolvedUrlCache[track.id] = resolved.streamUrl
                        return track.copy(
                            streamUrl = resolved.streamUrl,
                            imageUrl = if (track.imageUrl.isNullOrBlank()) song.imageUrl else track.imageUrl,
                            album = if (track.album.isNullOrBlank()) song.album else track.album,
                            durationMs = song.durationMs,
                        )
                    }
                }
            }
            if (track.title.isNotBlank()) {
                val q = "${track.title} ${track.artist}".trim()
                search(q, limit = 3).firstOrNull()?.let { match ->
                    val resolved = resolve(match, dataSaver)
                    if (!resolved.streamUrl.isNullOrEmpty()) {
                        resolvedUrlCache[track.id] = resolved.streamUrl
                        return track.copy(
                            streamUrl = resolved.streamUrl,
                            imageUrl = if (track.imageUrl.isNullOrBlank()) match.imageUrl else track.imageUrl,
                            album = if (track.album.isNullOrBlank()) match.album else track.album,
                            durationMs = match.durationMs,
                        )
                    }
                }
            }
        }

        // 1. Instant on-device DES decryption (0ms, no network).
        if (encUrl.isNotEmpty() && !encUrl.startsWith("http")) {
            SaavnDes.decrypt(encUrl, targetBitrate)?.takeIf { it.startsWith("http") }?.let {
                resolvedUrlCache[track.id] = it
                return track.copy(streamUrl = it)
            }
            SaavnDes.decryptNative(encUrl)?.takeIf { it.startsWith("http") }?.let {
                resolvedUrlCache[track.id] = it
                return track.copy(streamUrl = it)
            }
        }

        // 2. JioSaavn auth-token network fallback (short-lived; small TTL + timeout).
        try {
            if (encUrl.isNotEmpty() && !encUrl.startsWith("http")) {
                val url = "https://www.jiosaavn.com/api.php?__call=song.generateAuthToken" +
                    "&url=${enc(encUrl)}&bitrate=$targetBitrate&api_version=4&_format=json&ctx=web6dot0&_marker=0"
                val data = http.getJson(url, ttlMs = 1200, timeoutMs = 1500)
                val link = data.str("auth_url")
                if (!link.isNullOrEmpty()) {
                    resolvedUrlCache[track.id] = link
                    return track.copy(streamUrl = link)
                }
            }
        } catch (_: Exception) {
        }

        // 3. Cross-source YouTube fallback (Stage 4).
        try {
            val fb = ytFallback.searchAndResolve("${track.title} ${track.artist}", track)
            if (fb?.streamUrl?.startsWith("http") == true) {
                resolvedUrlCache[track.id] = fb.streamUrl
                return fb
            }
        } catch (_: Exception) {
        }

        return track
    }

    /** Result list lives at `results` | `data.results` | `data`. */
    private fun extractResults(data: JsonObject): List<JsonObject> {
        val raw: JsonElement? = data["results"]
            ?: data.obj("data")?.get("results")
            ?: data["data"]
        return raw.asArr().mapNotNull { it.asObj() }
    }

    /** JSON -> Track. Pre-decrypts the stream URL at parse time for 0ms start latency. */
    private fun toTrack(r: JsonObject): Track {
        val rawTitle = (r.str("title") ?: r.str("name") ?: "Unknown")
        val img = r.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")

        val moreInfo = r.obj("more_info")
        val encUrl = moreInfo.str("encrypted_media_url")
        val supports320 = moreInfo.str("320kbps") == "true"
        var resolvedDirectUrl: String? = null
        if (!encUrl.isNullOrEmpty()) {
            val targetBitrate = if (supports320) "320" else "160"
            resolvedDirectUrl = SaavnDes.decrypt(encUrl, targetBitrate)
                ?: SaavnDes.decryptNative(encUrl)
            if (resolvedDirectUrl != null) {
                val songId = r.str("id") ?: rawTitle
                resolvedUrlCache[songId] = resolvedDirectUrl
            }
        }

        val isEpisode = r.str("type") == "episode"
        val showTitle = moreInfo.str("show_title")

        var artistStr = if (isEpisode && !showTitle.isNullOrBlank()) showTitle else "Unknown Artist"
        val subtitle = r.str("subtitle")
        if (!subtitle.isNullOrEmpty()) {
            artistStr = subtitle
        } else if (!isEpisode) {
            val primaryArtists = moreInfo.obj("artistMap").arr("primary_artists")
            if (primaryArtists != null) {
                val primary = primaryArtists.mapNotNull { it.asObj().str("name") }
                    .filter { it.isNotEmpty() }
                    .joinToString(", ")
                if (primary.isNotEmpty()) artistStr = primary
            }
        }

        val durRaw = moreInfo.str("duration") ?: r.str("duration")
        val durMs = durRaw?.trim()?.toLongOrNull()?.let { it * 1000 }

        val rawSingers = moreInfo.str("singers")?.takeIf { it.isNotBlank() }?.let { decodeHtml(it) }
        val rawMusic = moreInfo.str("music")?.takeIf { it.isNotBlank() }?.let { decodeHtml(it) }
        val rawLyrics = moreInfo.str("lyrics")?.takeIf { it.isNotBlank() }?.let { decodeHtml(it) }
        val rawLabel = moreInfo.str("label")?.takeIf { it.isNotBlank() }?.let { decodeHtml(it) }
        val rawCopyright = moreInfo.str("copyright_text")?.takeIf { it.isNotBlank() }?.let { decodeHtml(it) }

        return Track(
            id = r.str("id") ?: rawTitle,
            title = decodeHtml(rawTitle),
            artist = decodeHtml(artistStr),
            album = if (isEpisode) "Podcast" else decodeHtml(moreInfo.str("album") ?: ""),
            imageUrl = img,
            streamUrl = resolvedDirectUrl ?: encUrl,
            source = Track.SOURCE_SAAVN,
            durationMs = durMs,
            year = r.str("year"),
            singers = rawSingers,
            composers = rawMusic,
            lyricists = rawLyrics,
            label = rawLabel,
            copyright = rawCopyright,
        )
    }

    /** Fetch complete track details for a JioSaavn song ID / PID. */
    suspend fun getSongById(id: String): Track? {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return null
        return try {
            val url = "https://www.jiosaavn.com/api.php?__call=song.getDetails&pids=${enc(cleanId)}&api_version=4&_format=json&ctx=web6dot0"
            val data = http.getJson(url, ttlMs = MusicCache.TTL_24H, timeoutMs = 8_000)
            val songs = data.arr("songs")
            val songObj = songs?.firstOrNull()?.asObj() ?: data.obj(cleanId)
            if (songObj != null) toTrack(songObj) else null
        } catch (_: Exception) {
            null
        }
    }

    // ---- Albums (movie soundtracks) ----------------------------------------
    // Ported from `SaavnSource.searchAlbums` / `getAlbumDetails` + their heuristic
    // helpers. JioSaavn has no clean "album" entity for Indian film music, so the
    // Flutter app consolidates raw album + song results into de-duplicated movie
    // editions (grouped by normalized movie name + language + year). Preserved 1:1.

    /** Mutable accumulator for one movie edition during consolidation. */
    private class MovieGroup(
        var canonicalTitle: String,
        val norm: String,
        var image: String?,
        var music: String?,
        var year: String?,
        var language: String,
        var albumId: String?,
        var officialSongCount: Int,
    )

    /** Search JioSaavn for consolidated full-movie albums. */
    suspend fun searchAlbums(query: String, limit: Int = 15): List<MovieAlbum> {
        val cleanQ = query.trim()
        if (cleanQ.isEmpty()) return emptyList()

        try {
            val albumUrl = "https://www.jiosaavn.com/api.php?__call=search.getAlbumResults" +
                "&q=${enc(cleanQ)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=30&p=1"
            val songUrl = "https://www.jiosaavn.com/api.php?__call=search.getResults" +
                "&q=${enc(cleanQ)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=40&p=1"

            val (albumData, songData) = coroutineScope {
                val a = async { runCatching { http.getJson(albumUrl, timeoutMs = 6000) }.getOrNull() }
                val s = async { runCatching { http.getJson(songUrl, timeoutMs = 6000) }.getOrNull() }
                a.await() to s.await()
            }

            val albumResults = (albumData?.get("results") as? JsonElement
                ?: albumData?.obj("data")?.get("results"))
                .asArr().mapNotNull { it.asObj() }
            val songResults = (songData?.get("results") as? JsonElement
                ?: songData?.obj("data")?.get("results"))
                .asArr().mapNotNull { it.asObj() }

            val parsedTracks = songResults.map { toTrack(it) }
            val movieGroups = LinkedHashMap<String, MovieGroup>()

            fun registerMovieEntity(
                rawTitle: String,
                image: String? = null,
                music: String? = null,
                year: String? = null,
                lang: String? = null,
                albumId: String? = null,
                officialSongCount: Int? = null,
            ) {
                if (isDialogueOrJunk(rawTitle)) return
                if (isCompilationTitle(rawTitle) && !rawTitle.lowercase().contains("from")) return

                val movieTitle = extractMovieName(rawTitle, fallback = rawTitle)
                val norm = normalizeMovieName(movieTitle)
                if (norm.length < 2) return

                val cleanYear = if (year != null && year.length == 4) year else ""
                val cleanLang = lang?.lowercase()?.trim().orEmpty()
                val targetKey = when {
                    cleanYear.isNotEmpty() -> "${norm}_${cleanLang}_$cleanYear"
                    cleanLang.isNotEmpty() -> "${norm}_$cleanLang"
                    else -> norm
                }

                val group = movieGroups.getOrPut(targetKey) {
                    var displayTitle = movieTitle
                    if (cleanLang.isNotEmpty() && !movieTitle.lowercase().contains(cleanLang)) {
                        val capLang = cleanLang.replaceFirstChar { it.uppercase() }
                        displayTitle = "$movieTitle ($capLang)"
                    }
                    if (cleanYear.isNotEmpty() && !displayTitle.contains(cleanYear)) {
                        displayTitle = "$displayTitle ($cleanYear)"
                    }
                    MovieGroup(
                        canonicalTitle = displayTitle,
                        norm = norm,
                        image = image,
                        music = music,
                        year = if (cleanYear.isNotEmpty()) cleanYear else year,
                        language = cleanLang,
                        albumId = albumId,
                        officialSongCount = officialSongCount ?: 0,
                    )
                }

                if (!albumId.isNullOrEmpty()) {
                    if (group.albumId == null || (officialSongCount ?: 0) > group.officialSongCount) {
                        group.albumId = albumId
                        group.officialSongCount = officialSongCount ?: 0
                    }
                }
                if (group.image == null && image != null) group.image = image
                if (group.music.isNullOrEmpty() && !music.isNullOrEmpty()) group.music = music
                if (group.year == null && year != null) group.year = year
                if (group.language.isEmpty() && cleanLang.isNotEmpty()) group.language = cleanLang
            }

            // 1. Official album results.
            for (a in albumResults) {
                val title = a.str("title") ?: a.str("name") ?: ""
                val img = a.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                val music = a.obj("more_info").str("music") ?: a.str("subtitle")
                val songCount = (a.obj("more_info").str("song_count") ?: a.str("song_count"))
                    ?.trim()?.toIntOrNull() ?: 0
                registerMovieEntity(
                    rawTitle = title, image = img, music = music,
                    year = a.str("year"), lang = a.str("language"),
                    albumId = a.str("id"), officialSongCount = songCount,
                )
            }

            // 2. Songs with explicit (From "Movie") provenance.
            for (s in songResults) {
                val title = s.str("title") ?: s.str("name") ?: ""
                val alb = s.obj("more_info").str("album") ?: s.str("album") ?: ""
                val img = s.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                val primaryArtists = s.obj("more_info").obj("artistMap").arr("primary_artists")
                val music = if (primaryArtists != null) {
                    primaryArtists.mapNotNull { it.asObj().str("name") }
                        .filter { it.isNotEmpty() }.joinToString(", ")
                } else {
                    s.str("subtitle")
                }
                if (title.lowercase().contains("from") || alb.lowercase().contains("from")) {
                    registerMovieEntity(
                        rawTitle = if (title.lowercase().contains("from")) title else alb,
                        image = img, music = music, year = s.str("year"), lang = s.str("language"),
                    )
                }
            }

            val qNorm = normalizeMovieName(cleanQ)
            if (qNorm.length >= 3 && movieGroups.values.none { it.norm == qNorm }) {
                registerMovieEntity(rawTitle = cleanQ)
            }

            // 3. Assemble one unified MovieAlbum per edition with verified tracks.
            val finalAlbums = ArrayList<MovieAlbum>()
            for (group in movieGroups.values) {
                val canonicalTitle = group.canonicalTitle
                val movieNorm = group.norm
                val groupLang = group.language.lowercase().trim()
                val groupYear = group.year?.toIntOrNull()

                val movieTracks = ArrayList<Track>()
                val seenSongKeys = HashSet<String>()

                for (t in parsedTracks) {
                    if (isDialogueOrJunk(t.title) || isDialogueOrJunk(t.album ?: "")) continue
                    if (groupLang.isNotEmpty() && t.album != null && crossLanguage(t.album!!, groupLang)) continue

                    val trackYear = t.year?.toIntOrNull()
                    if (groupYear != null && trackYear != null && kotlin.math.abs(groupYear - trackYear) > 3) continue

                    if (isSongFromMovie(t.title, t.album ?: "", canonicalTitle, movieNorm)) {
                        val cleanTitle = cleanSongTitle(t.title)
                        val songKey = normalizeMovieName(cleanTitle)
                        if (songKey.isNotEmpty() && seenSongKeys.add(songKey)) {
                            movieTracks.add(t.copy(title = cleanTitle))
                        }
                    }
                }

                if (movieTracks.isNotEmpty() || (group.albumId != null && group.officialSongCount > 1)) {
                    val effectiveAlbumId = group.albumId ?: "movie_${slug(canonicalTitle)}"
                    val musicDir = group.music ?: movieTracks.firstOrNull()?.artist ?: "Soundtrack"
                    val coverImage = group.image ?: movieTracks.firstOrNull()?.imageUrl

                    val album = MovieAlbum(
                        id = effectiveAlbumId,
                        title = canonicalTitle,
                        subtitle = "$musicDir • Full Movie Album",
                        imageUrl = coverImage,
                        year = group.year,
                        language = group.language.ifEmpty { null },
                        songCount = if (movieTracks.isNotEmpty()) movieTracks.size else group.officialSongCount,
                        musicDirector = musicDir,
                        tracks = movieTracks,
                    )
                    synthesizedAlbums[effectiveAlbumId] = album
                    synthesizedAlbums["movie_${slug(canonicalTitle)}"] = album
                    finalAlbums.add(album)
                }
            }

            finalAlbums.sortWith(Comparator { a, b ->
                val aMatch = normalizeMovieName(a.title).let { it == qNorm || it.startsWith(qNorm) }
                val bMatch = normalizeMovieName(b.title).let { it == qNorm || it.startsWith(qNorm) }
                when {
                    aMatch && !bMatch -> -1
                    !aMatch && bMatch -> 1
                    else -> b.songCount.compareTo(a.songCount)
                }
            })
            return finalAlbums
        } catch (_: Exception) {
            return emptyList()
        }
    }

    /** Fetch a complete full-movie album tracklist + metadata by album id. */
    suspend fun getAlbumDetails(albumId: String): MovieAlbum? {
        if (albumId.isEmpty()) return null
        synthesizedAlbums[albumId]?.let { if (it.tracks.size > 1) return it }

        try {
            var movieQuery = ""
            var officialMusic: String? = null
            var officialImg: String? = null
            var officialYear: String? = null
            var officialLang: String? = null
            var baseTracks: List<Track> = emptyList()

            if (!albumId.startsWith("movie_")) {
                val url = "https://www.jiosaavn.com/api.php?__call=content.getAlbumDetails" +
                    "&albumid=${enc(albumId)}&_format=json&_marker=0&api_version=4&ctx=web6dot0"
                val data = http.getJson(url, timeoutMs = 6000)
                if (data["id"] != null || data["title"] != null) {
                    val rawTitle = data.str("title") ?: data.str("name") ?: ""
                    movieQuery = extractMovieName(rawTitle, fallback = rawTitle)
                    officialMusic = data.obj("more_info").str("music") ?: data.str("subtitle")
                    officialImg = data.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                    officialYear = data.str("year")
                    officialLang = data.str("language")
                    val songsRaw = data["list"] ?: data["songs"]
                    baseTracks = songsRaw.asArr().mapNotNull { it.asObj() }.map { toTrack(it) }
                }
            } else {
                val existing = synthesizedAlbums[albumId]
                if (existing != null) {
                    movieQuery = existing.title
                    officialMusic = existing.musicDirector
                    officialImg = existing.imageUrl
                    officialYear = existing.year
                    officialLang = existing.language
                    baseTracks = existing.tracks
                } else {
                    movieQuery = albumId.removePrefix("movie_").replace("_", " ")
                }
            }

            if (movieQuery.isEmpty() && baseTracks.isEmpty()) return synthesizedAlbums[albumId]

            val fullTracklist = ArrayList<Track>()
            val seenSongKeys = HashSet<String>()

            // 1. Base official album tracks.
            for (t in baseTracks) {
                if (isDialogueOrJunk(t.title)) continue
                val cleanT = cleanSongTitle(t.title)
                val key = normalizeMovieName(cleanT)
                if (key.isNotEmpty() && seenSongKeys.add(key)) fullTracklist.add(t.copy(title = cleanT))
            }

            // Authentic official album (>1) → return immediately (no cross-language mixing).
            if (fullTracklist.size > 1) {
                val musicDir = officialMusic ?: fullTracklist.first().artist
                val coverImg = officialImg ?: fullTracklist.first().imageUrl
                val album = MovieAlbum(
                    id = albumId,
                    title = movieQuery.ifEmpty { baseTracks.firstOrNull()?.album ?: "Album" },
                    subtitle = "$musicDir • Full Movie Album",
                    imageUrl = coverImg,
                    year = officialYear,
                    language = officialLang,
                    songCount = fullTracklist.size,
                    musicDirector = musicDir,
                    tracks = fullTracklist,
                )
                synthesizedAlbums[albumId] = album
                return album
            }

            // 2. Otherwise search for movie songs in the same language.
            val cleanLang = officialLang?.lowercase()?.trim().orEmpty()
            val searchQuery = if (cleanLang.isNotEmpty() && !movieQuery.lowercase().contains(cleanLang)) {
                "$movieQuery $cleanLang"
            } else {
                movieQuery
            }
            val searchSongUrl = "https://www.jiosaavn.com/api.php?__call=search.getResults" +
                "&q=${enc(searchQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=40&p=1"
            val songData = http.getJson(searchSongUrl, timeoutMs = 6000)
            val searchedTracks = songData["results"].asArr().mapNotNull { it.asObj() }.map { toTrack(it) }
            val movieNorm = normalizeMovieName(movieQuery)
            val targetYear = officialYear?.toIntOrNull()

            for (t in searchedTracks) {
                if (isDialogueOrJunk(t.title) || isDialogueOrJunk(t.album ?: "")) continue
                if (cleanLang.isNotEmpty() && t.album != null && crossLanguage(t.album!!, cleanLang)) continue
                val trackYear = t.year?.toIntOrNull()
                if (targetYear != null && trackYear != null && kotlin.math.abs(targetYear - trackYear) > 3) continue

                if (isSongFromMovie(t.title, t.album ?: "", movieQuery, movieNorm)) {
                    val cleanT = cleanSongTitle(t.title)
                    val key = normalizeMovieName(cleanT)
                    if (key.isNotEmpty() && seenSongKeys.add(key)) fullTracklist.add(t.copy(title = cleanT))
                }
            }

            val musicDir = officialMusic ?: fullTracklist.firstOrNull()?.artist ?: "Various Artists"
            val coverImg = officialImg ?: fullTracklist.firstOrNull()?.imageUrl
            val enriched = MovieAlbum(
                id = albumId,
                title = movieQuery,
                subtitle = "$musicDir • Full Movie Album",
                imageUrl = coverImg,
                year = officialYear,
                language = officialLang,
                songCount = fullTracklist.size,
                musicDirector = musicDir,
                tracks = fullTracklist,
            )
            synthesizedAlbums[albumId] = enriched
            synthesizedAlbums["movie_${slug(movieQuery)}"] = enriched
            return enriched
        } catch (_: Exception) {
        }
        return synthesizedAlbums[albumId]
    }

    /** True if [album] names a language other than [groupLang] (avoid mixing editions). */
    private fun crossLanguage(album: String, groupLang: String): Boolean {
        val a = album.lowercase()
        if (a.contains("tamil") && groupLang == "telugu") return true
        if (a.contains("hindi") && groupLang == "telugu") return true
        if (a.contains("telugu") && groupLang == "hindi") return true
        if (a.contains("tamil") && groupLang == "hindi") return true
        if (a.contains("telugu") && groupLang == "tamil") return true
        if (a.contains("hindi") && groupLang == "tamil") return true
        if (a.contains("malayalam") && groupLang != "malayalam") return true
        if (a.contains("kannada") && groupLang != "kannada") return true
        return false
    }

    /** Search JioSaavn for online playlists. */
    suspend fun searchPlaylists(query: String, limit: Int = 12): List<OnlinePlaylist> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        try {
            val url = "https://www.jiosaavn.com/api.php?__call=search.getPlaylistResults&q=${enc(q)}" +
                "&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=$limit&p=1"
            val data = http.getJson(url, ttlMs = 15 * 60 * 1000L, timeoutMs = 5000)
            val results = extractResults(data)
            return results.mapNotNull { r ->
                val id = r.str("id") ?: return@mapNotNull null
                val title = r.str("title") ?: r.str("name") ?: "Playlist"
                val img = r.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                val more = r.obj("more_info")
                val songCount = (more.str("song_count") ?: r.str("subtitle"))
                    ?.filter { it.isDigit() }?.toIntOrNull() ?: 0
                OnlinePlaylist(
                    id = id,
                    title = decodeHtml(title),
                    subtitle = r.str("subtitle") ?: "$songCount songs",
                    imageUrl = img,
                    songCount = songCount,
                    language = more.str("language"),
                    source = "saavn",
                    description = more.str("firstname")?.let { "Curated by $it" },
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
    }

    /** Fetch online playlist tracklist & metadata by playlist id. */
    suspend fun getPlaylistDetails(playlistId: String, forceRefresh: Boolean = false): OnlinePlaylistDetails? {
        if (playlistId.isBlank()) return null
        if (!forceRefresh) {
            playlistDetailsCache[playlistId]?.let { return it }
        }
        val ttl = if (forceRefresh) 0L else 30 * 60 * 1000L
        try {
            val url = "https://www.jiosaavn.com/api.php?__call=playlist.getDetails&listid=${enc(playlistId)}" +
                "&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            val data = http.getJson(url, ttlMs = ttl, timeoutMs = 12000)
            val id = data.str("id") ?: playlistId
            val title = data.str("title") ?: data.str("name") ?: "Playlist"
            val img = data.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
            val more = data.obj("more_info")
            val fanCount = more.str("fan_count")
            val songsRaw = data["list"] ?: data["songs"]
            val tracks = songsRaw.asArr().mapNotNull { it.asObj() }.mapNotNull {
                runCatching { toTrack(it) }.getOrNull()
            }
            if (tracks.isEmpty()) return null
            val details = OnlinePlaylistDetails(
                id = id,
                title = decodeHtml(title),
                subtitle = "${tracks.size} songs" + (if (!fanCount.isNullOrBlank()) " • $fanCount followers" else ""),
                description = more.str("firstname")?.let { "Created by $it" } ?: "Curated Playlist",
                imageUrl = img ?: tracks.firstOrNull()?.imageUrl,
                tracks = tracks,
                fanCount = fanCount,
                source = "saavn",
            )
            playlistDetailsCache[playlistId] = details
            return details
        } catch (_: Exception) {
            return null
        }
    }

    /** Curated & trending playlists for the Home screen shelf from JioSaavn's live editorial APIs. */
    suspend fun featuredPlaylists(limit: Int = 15, forceRefresh: Boolean = false): List<OnlinePlaylist> {
        val ttl = if (forceRefresh) 0L else 30 * 60 * 1000L
        try {
            val (playlistsData, chartsData) = coroutineScope {
                val p = async {
                    val url = "https://www.jiosaavn.com/api.php?__call=content.getFeaturedPlaylists&fetch_from_serialized_files=true&languages=telugu,tamil,hindi,english&p=1&n=20&_format=json&_marker=0&api_version=4&ctx=web6dot0"
                    runCatching { http.getJson(url, ttlMs = ttl, timeoutMs = 6000) }.getOrNull()
                }
                val c = async {
                    val url = "https://www.jiosaavn.com/api.php?__call=content.getCharts&api_version=4&_format=json&ctx=web6dot0"
                    runCatching { http.getJsonList(url, ttlMs = ttl, timeoutMs = 6000) }.getOrDefault(JsonArray(emptyList()))
                }
                p.await() to c.await()
            }

            val out = ArrayList<OnlinePlaylist>()
            val seen = HashSet<String>()

            // 1. Ingest charts first (official Top 50 Superhits & Trending Today)
            for (el in chartsData) {
                val obj = el.asObj() ?: continue
                val id = obj.str("id") ?: continue
                val title = obj.str("title") ?: continue
                if (seen.add(id)) {
                    val img = obj.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                    val count = obj.str("count")?.toIntOrNull() ?: 50
                    out.add(
                        OnlinePlaylist(
                            id = id,
                            title = decodeHtml(title),
                            subtitle = "Official Chart • $count songs",
                            imageUrl = img,
                            songCount = count,
                            source = "saavn",
                        )
                    )
                }
            }

            // 2. Ingest featured editorial playlists
            if (playlistsData != null) {
                val list = extractResults(playlistsData)
                for (obj in list) {
                    val id = obj.str("id") ?: continue
                    val title = obj.str("title") ?: continue
                    if (seen.add(id)) {
                        val img = (obj.str("image") ?: obj.obj("more_info")?.str("square_image"))
                            ?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                        val more = obj.obj("more_info")
                        val songCount = more?.str("song_count")?.toIntOrNull()
                            ?: obj.str("subtitle")?.filter { it.isDigit() }?.toIntOrNull()
                            ?: 30
                        val sub = obj.str("subtitle")?.ifBlank { null } ?: "$songCount songs"
                        out.add(
                            OnlinePlaylist(
                                id = id,
                                title = decodeHtml(title),
                                subtitle = sub,
                                imageUrl = img,
                                songCount = songCount,
                                language = more?.str("language"),
                                source = "saavn",
                            )
                        )
                    }
                }
            }

            if (out.isNotEmpty()) {
                if (forceRefresh && out.size > 1) {
                    val rot = (1 until out.size).random()
                    val rotated = out.drop(rot) + out.take(rot)
                    return rotated.take(limit)
                }
                return out.take(limit)
            }
        } catch (_: Exception) {
        }

        // Fallback to search if editorial is unavailable
        val topPicks = searchPlaylists("top viral trending hits", limit)
        if (topPicks.isNotEmpty()) return topPicks
        return emptyList()
    }

    /** Search podcasts & talk shows via JioSaavn. */
    suspend fun searchPodcasts(query: String, limit: Int = 10): List<PodcastShow> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        try {
            val url = "https://www.jiosaavn.com/api.php?__call=autocomplete.get&query=${enc(q)}" +
                "&_format=json&_marker=0&api_version=4&ctx=web6dot0"
            val data = http.getJson(url, ttlMs = 15 * 60 * 1000L, timeoutMs = 4000)
            val shows = data.obj("shows")?.get("data").asArr().mapNotNull { it.asObj() }
            if (shows.isNotEmpty()) {
                return shows.take(limit).map { s ->
                    val id = s.str("id") ?: ""
                    val title = s.str("title") ?: "Podcast"
                    val img = s.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                    val more = s.obj("more_info")
                    val season = more.str("season_number")?.toIntOrNull() ?: 1
                    PodcastShow(
                        id = id,
                        title = decodeHtml(title),
                        publisher = s.str("description") ?: "JioSaavn Podcast",
                        description = "Season $season",
                        imageUrl = img,
                        seasonNumber = season,
                        source = "saavn",
                    )
                }
            }
        } catch (_: Exception) {
        }
        return emptyList()
    }

    /** Curated top podcasts for the Home / Search screen with live JioSaavn show API. */
    suspend fun featuredPodcasts(limit: Int = 15, forceRefresh: Boolean = false): List<PodcastShow> {
        val ttl = if (forceRefresh) 0L else 45 * 60 * 1000L
        try {
            val url = "https://www.jiosaavn.com/api.php?__call=content.getTopShows&languages=telugu,hindi,english&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=25"
            val data = http.getJson(url, ttlMs = ttl, timeoutMs = 6000)
            val items = extractResults(data)
            val shows = ArrayList<PodcastShow>()
            val seen = HashSet<String>()
            for (s in items) {
                val id = s.str("id") ?: continue
                val title = s.str("title") ?: continue
                if (seen.add(id)) {
                    val more = s.obj("more_info")
                    val img = (more?.str("square_image") ?: s.str("image"))
                        ?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                    val season = more?.str("season_number")?.toIntOrNull() ?: 1
                    val publisher = s.str("secondary_subtitle")?.ifBlank { null }
                        ?: s.str("subtitle")?.ifBlank { null }
                        ?: "JioSaavn Original"
                    shows.add(
                        PodcastShow(
                            id = id,
                            title = decodeHtml(title),
                            publisher = publisher,
                            description = "Season $season",
                            imageUrl = img,
                            seasonNumber = season,
                            source = "saavn",
                        )
                    )
                }
            }
            if (shows.isNotEmpty()) {
                if (forceRefresh && shows.size > 1) {
                    val rot = (1 until shows.size).random()
                    val rotated = shows.drop(rot) + shows.take(rot)
                    return rotated.take(limit)
                }
                return shows.take(limit)
            }
        } catch (_: Exception) {
        }

        val searched = searchPodcasts("stories talk podcast", limit)
        if (searched.isNotEmpty()) return searched
        return emptyList()
    }

    /**
     * Fetch authentic podcast episodes for a given show ID.
     * Uses JioSaavn's official `show.getAllEpisodes` endpoint and decrypts audio streams.
     * Guaranteed to return episodes with [Track.album] == "Podcast" so NowPlaying activates podcast mode.
     */
    suspend fun getPodcastEpisodes(showId: String, showTitle: String? = null): List<Track> {
        val cacheKey = "podcast_episodes_$showId"
        cache.getTracks(cacheKey)?.takeIf { it.isNotEmpty() }?.let { return it }

        if (showId.isNotBlank() && !showId.startsWith("custom_")) {
            try {
                val url = "https://www.jiosaavn.com/api.php?__call=show.getAllEpisodes&show_id=${enc(showId)}" +
                    "&_format=json&_marker=0&api_version=4&ctx=web6dot0"
                val epArray = http.getJsonList(url, ttlMs = MusicCache.TTL_24H, timeoutMs = 4500)
                val tracks = epArray.mapNotNull { it.asObj() }.mapNotNull { r ->
                    runCatching {
                        val rawTitle = r.str("title") ?: r.str("name") ?: "Episode"
                        val moreInfo = r.obj("more_info")
                        val encUrl = moreInfo.str("encrypted_media_url")
                        var resolvedDirectUrl: String? = null
                        if (!encUrl.isNullOrEmpty()) {
                            // Decrypt native stream first; podcasts are often hosted on external CDNs or 96/160
                            val decrypted = SaavnDes.decryptNative(encUrl)
                                ?: SaavnDes.decrypt(encUrl, "160")
                            if (decrypted != null) {
                                // If wrapped in ad tracker like pdst.fm/e/..., unwrap to direct audio stream
                                resolvedDirectUrl = if (decrypted.contains("pdst.fm/e/")) {
                                    val target = decrypted.substringAfter("pdst.fm/e/")
                                    if (target.startsWith("http")) target else "https://$target"
                                } else {
                                    decrypted
                                }
                                val songId = r.str("id") ?: rawTitle
                                resolvedUrlCache[songId] = resolvedDirectUrl
                            }
                        }
                        val durRaw = moreInfo.str("duration") ?: r.str("duration")
                        val durMs = durRaw?.trim()?.toLongOrNull()?.let { it * 1000 }
                        val img = r.str("image")?.replace("150x150", "500x500")?.replace("50x50", "500x500")
                            ?: moreInfo.str("square_image")
                        val epShowTitle = moreInfo.str("show_title") ?: showTitle ?: "Podcast"
                        val releaseDate = moreInfo.str("release_date") ?: r.str("year")

                        Track(
                            id = r.str("id") ?: "pod_${System.currentTimeMillis()}_${rawTitle.hashCode()}",
                            title = decodeHtml(rawTitle),
                            artist = decodeHtml(epShowTitle),
                            album = "Podcast", // Dedicated Podcast Mode in NowPlaying
                            imageUrl = img,
                            streamUrl = resolvedDirectUrl ?: encUrl,
                            source = Track.SOURCE_SAAVN,
                            durationMs = durMs,
                            year = releaseDate,
                        )
                    }.getOrNull()
                }
                if (tracks.isNotEmpty()) {
                    cache.putTracks(cacheKey, tracks, ttlMs = MusicCache.TTL_24H)
                    return tracks
                }
            } catch (_: Exception) {
            }
        }

        // Targeted fallback: Query specifically for podcast episodes, NEVER general songs
        val fallbackQuery = if (!showTitle.isNullOrBlank()) "$showTitle podcast episode" else "podcast episode"
        return try {
            val ytTracks = ytFallback.search(fallbackQuery, 20)
            ytTracks.map { it.copy(album = "Podcast") }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private fun tokenize(text: String): List<String> =
            text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

        private fun normalizeMovieName(name: String): String =
            name.lowercase().replace(Regex("[^a-z0-9]"), "").trim()

        private fun slug(name: String): String =
            name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim()

        private val COMPILATION_MARKERS = listOf(
            "hits", "best of", "top 10", "top 20", "top 50", "top 100", "chartbuster",
            "celebration", "celebrations", "valentine", "monsoon", "summer", "peppy",
            "romantic", "motivational", "superhits", "blockbuster", "jukebox", "special",
            "collection", "collections", "duets", "tribute", "anniversary", "greatest",
            "essentials", "compilation", "anthology", "mashup", "remixes", "party mix",
            "dj mix", "acoustic hits", "melody hits", "golden melodies",
        )

        private fun isCompilationTitle(text: String): Boolean {
            val t = text.lowercase()
            return COMPILATION_MARKERS.any { t.contains(it) }
        }

        private val JUNK_MARKERS = listOf(
            "dialogue", "trailer theme", "teaser theme", "kumauni", "ringtone", "dj remix", "mashup",
        )

        private fun isDialogueOrJunk(title: String): Boolean {
            val t = title.lowercase()
            return JUNK_MARKERS.any { t.contains(it) }
        }

        private val FROM_MOVIE = Regex(
            "(?:from|\\(from|\\[from)\\s+[\"“”']?([^)\"“”'\\]\\-]+)",
            RegexOption.IGNORE_CASE,
        )
        private val BRACKET_LANG_TAG = Regex(
            "\\s*[(\\[](?:Telugu|Tamil|Hindi|Kannada|Malayalam|Bengali|Bhojpuri|Punjabi|Marathi|Gujarati|Audio|Lyrical|Video|Single|OST|Original|Soundtrack|Dialogues|Theme|Trailer|Teaser|Score|Background Score|BGM|Deluxe|Deluxe Edition|Remix|Mashup)[)\\]]",
            RegexOption.IGNORE_CASE,
        )
        private val TRAILING_LANG_TAG = Regex(
            "\\s*-\\s*(?:Telugu|Tamil|Hindi|Kannada|Malayalam|Bengali|Bhojpuri|Punjabi|Marathi|Gujarati|Audio|Lyrical|Video|Single|OST|Original|Soundtrack|Dialogues|Theme|Trailer|Teaser|Kumauni album|Official Remix|Remix|Mashup|Original Background Score).*$",
            RegexOption.IGNORE_CASE,
        )
        private val TRAILING_OST = Regex(
            "\\s+(?:OST|Original Soundtrack|Original Motion Picture Soundtrack|Original Score|Background Score|BGM|Vol\\s*-\\s*\\d+|Vol\\s*\\d+|Side\\s*-\\s*[A-Z]|Side\\s*[A-Z]|Trailer Theme|Teaser Theme|Theme|Dialogues|Deluxe Edition|Deluxe)$",
            RegexOption.IGNORE_CASE,
        )
        private val OPEN_CLOSE_BRACKETS = Regex("[(\\[\\])]")
        private val TRAILING_PUNCT = Regex("[\\s\\-_:|,]+$")

        private fun extractMovieName(title: String, fallback: String = ""): String {
            var t = decodeHtml(title)
            FROM_MOVIE.find(t)?.let { t = it.groupValues[1].trim() }
            t = t.replace(BRACKET_LANG_TAG, "")
            t = t.replace(TRAILING_LANG_TAG, "")
            t = t.replace(TRAILING_OST, "")
            t = t.replace(OPEN_CLOSE_BRACKETS, "")
            t = t.replace(TRAILING_PUNCT, "").trim()
            return if (t.length >= 2) t else fallback.trim()
        }

        private val FROM_PAREN = Regex("\\(from\\s+[^)]+\\)", RegexOption.IGNORE_CASE)
        private val FROM_SQUARE = Regex("\\[from\\s+[^\\]]+\\]", RegexOption.IGNORE_CASE)
        private val ANY_BRACKET = Regex("\\[[^\\]]*\\]|\\([^)]*\\)")
        private val SONG_TRAILING_TAG = Regex(
            "\\s*-\\s*(?:Telugu|Tamil|Hindi|Kannada|Malayalam|Bengali|Bhojpuri|Audio|Lyrical|Video|Single|OST|Original|Soundtrack|Full Song|HD|Lyric Video|Remix).*$",
            RegexOption.IGNORE_CASE,
        )

        private fun cleanSongTitle(title: String): String {
            var t = decodeHtml(title)
            t = t.replace(FROM_PAREN, "")
            t = t.replace(FROM_SQUARE, "")
            t = t.replace(ANY_BRACKET, "")
            t = t.replace(SONG_TRAILING_TAG, "")
            return t.trim()
        }

        private fun isSongFromMovie(
            trackTitle: String,
            trackAlbum: String,
            movieName: String,
            movieNorm: String,
        ): Boolean {
            val tTitle = decodeHtml(trackTitle).lowercase()
            val tAlb = decodeHtml(trackAlbum).lowercase()

            // 1. Explicit (From "Movie") provenance in title or album.
            for (text in listOf(tTitle, tAlb)) {
                val m = FROM_MOVIE.find(text) ?: continue
                val extractedNorm = normalizeMovieName(m.groupValues[1])
                if (extractedNorm == movieNorm) return true
                if (extractedNorm.startsWith(movieNorm) && extractedNorm.length <= movieNorm.length + 4) return true
                if (movieNorm.length >= 5 && extractedNorm.contains(movieNorm)) return true
            }

            if (isCompilationTitle(tAlb)) return false

            val albClean = extractMovieName(tAlb, fallback = tAlb)
            val albCleanNorm = normalizeMovieName(albClean)
            val albNorm = normalizeMovieName(tAlb)
            if (albCleanNorm == movieNorm || albNorm == movieNorm) return true

            val movieTokens = tokenize(movieName)
            val albTokens = tokenize(albClean)
            if (movieTokens.isEmpty() || albTokens.isEmpty()) return false

            if (movieTokens.size == 1) {
                val singleToken = movieTokens.first()
                if (albTokens.first() == singleToken && albTokens.size <= 4) return true
                if (albTokens.contains(singleToken) && albTokens.size <= 2) return true
                return false
            }

            val mLen = movieTokens.size
            var i = 0
            while (i <= albTokens.size - mLen) {
                var match = true
                for (j in 0 until mLen) {
                    if (albTokens[i + j] != movieTokens[j]) {
                        match = false
                        break
                    }
                }
                if (match && albTokens.size <= mLen + 3) return true
                i++
            }
            return false
        }
    }
}
