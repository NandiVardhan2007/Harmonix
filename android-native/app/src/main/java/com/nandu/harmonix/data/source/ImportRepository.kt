package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.ImportItem
import com.nandu.harmonix.data.model.ImportResult
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Public-link playlist/album/track importer for Spotify and YouTube (Music). Merges
 * `SpotifyImportService` + `YouTubeImportService`. Parses a pasted URL into an
 * [ImportResult] of [ImportItem]s, then resolves each item to a playable Harmonix
 * [Track] via [matchTrack] (JioSaavn studio audio first, cross-source YouTube fallback).
 *
 * Spotify Web API access is optional and OFF by default — [SettingsRepository] holds an
 * empty client id/secret unless the user set them, matching the native default; without
 * them the importer uses oEmbed + `__NEXT_DATA__` embed-page scraping, exactly like Flutter.
 */
@Singleton
class ImportRepository @Inject constructor(
    private val http: AppHttp,
    private val music: MusicRepository,
    private val youtubeEngine: YouTubeEngine,
    private val settings: SettingsRepository,
) {
    // ---- URL classification ------------------------------------------------

    fun isSpotifyUrl(input: String): Boolean {
        val t = input.trim()
        return t.contains("spotify.com/playlist/") || t.contains("spotify.com/album/") ||
            t.contains("spotify.com/track/") || t.contains("spotify.link/") ||
            t.contains("spotify.com/intl-")
    }

    fun isYouTubeUrl(input: String): Boolean {
        val t = input.trim().lowercase()
        return (t.contains("youtube.com/") || t.contains("youtu.be/") || t.contains("music.youtube.com/")) &&
            (t.contains("list=") || t.contains("/playlist") || t.contains("/album/") ||
                t.contains("/watch") || t.contains("youtu.be/"))
    }

    // ---- Spotify -----------------------------------------------------------

    /** Ports `SpotifyImportService.parseSpotifyUrl`. */
    suspend fun parseSpotifyUrl(url: String): ImportResult {
        var cleanUrl = url.trim()

        // 1. Resolve shortened/redirecting URLs to their canonical form.
        runCatching {
            val (finalUrl, _) = http.getTextAndUrl(cleanUrl, timeoutMs = 6000, headers = BROWSER_HEADERS)
            if (finalUrl.isNotEmpty()) cleanUrl = finalUrl
        }
        val baseUri = cleanUrl.substringBefore('?')

        // 2. Entity type + id.
        val entityMatch = SPOTIFY_ENTITY.find(baseUri)
        val entityType = entityMatch?.groupValues?.get(1)?.lowercase()
        val entityId = entityMatch?.groupValues?.get(2)

        var playlistTitle = "Imported Collection"
        var coverUrl: String? = null
        val items = ArrayList<ImportItem>()

        // 3. Official Spotify Web API (only if user configured credentials).
        val s = settings.settings.first()
        val cId = s.spotifyClientId.trim()
        val cSec = s.spotifyClientSecret.trim()
        if (cId.isNotEmpty() && cSec.isNotEmpty() && entityType != null && entityId != null) {
            runCatching {
                val auth = "Basic " + Base64.getEncoder().encodeToString("$cId:$cSec".toByteArray())
                val tokenBody = http.postForm(
                    "https://accounts.spotify.com/api/token",
                    body = "grant_type=client_credentials",
                    headers = mapOf("Authorization" to auth),
                    timeoutMs = 8000,
                )
                val token = tokenBody.strOf("access_token")
                if (!token.isNullOrEmpty()) {
                    val bearer = mapOf("Authorization" to "Bearer $token")
                    if (entityType == "playlist") {
                        val pl = http.getJson(
                            "https://api.spotify.com/v1/playlists/$entityId", ttlMs = 0, timeoutMs = 8000,
                        )
                        playlistTitle = pl.strOf("name") ?: playlistTitle
                        coverUrl = firstImageUrl(pl["images"]) ?: coverUrl
                        val tracksObj = pl["tracks"]?.jsonObjOrNull()
                        val total = tracksObj?.get("total")?.intOrNull() ?: 0
                        val raw = ArrayList<JsonElement>()
                        tracksObj?.get("items")?.jsonArrOrNull()?.let { raw.addAll(it) }
                        var offset = raw.size
                        while (offset < total && offset < 1000) {
                            val next = http.getJson(
                                "https://api.spotify.com/v1/playlists/$entityId/tracks?offset=$offset&limit=100",
                                ttlMs = 0, timeoutMs = 8000,
                            )
                            val nextItems = next["items"]?.jsonArrOrNull().orEmptyArr()
                            if (nextItems.isEmpty()) break
                            raw.addAll(nextItems)
                            offset += nextItems.size
                        }
                        for (it in raw) {
                            val o = it.jsonObjOrNull() ?: continue
                            val track = o["track"]?.jsonObjOrNull() ?: o
                            val tTitle = track.strOf("name")?.trim() ?: continue
                            if (tTitle.isEmpty()) continue
                            items.add(
                                ImportItem(
                                    title = tTitle,
                                    artist = joinArtists(track["artists"]),
                                    album = track["album"]?.jsonObjOrNull()?.strOf("name") ?: playlistTitle,
                                    artworkUrl = coverUrl,
                                ),
                            )
                        }
                        if (items.isNotEmpty()) return ImportResult(playlistTitle, coverUrl = coverUrl, items = items)
                    } else if (entityType == "album") {
                        val alb = http.getJson(
                            "https://api.spotify.com/v1/albums/$entityId", ttlMs = 0, timeoutMs = 8000,
                        )
                        playlistTitle = alb.strOf("name") ?: playlistTitle
                        coverUrl = firstImageUrl(alb["images"]) ?: coverUrl
                        for (it in alb["tracks"]?.jsonObjOrNull()?.get("items")?.jsonArrOrNull().orEmptyArr()) {
                            val t = it.jsonObjOrNull() ?: continue
                            val tTitle = t.strOf("name")?.trim() ?: continue
                            if (tTitle.isEmpty()) continue
                            items.add(
                                ImportItem(
                                    title = tTitle,
                                    artist = joinArtists(t["artists"]),
                                    album = playlistTitle,
                                    artworkUrl = coverUrl,
                                ),
                            )
                        }
                        if (items.isNotEmpty()) return ImportResult(playlistTitle, coverUrl = coverUrl, items = items)
                    }
                }
            }
        }

        // 4. oEmbed metadata (title + thumbnail).
        runCatching {
            val oembed = http.getJson(
                "https://open.spotify.com/oembed?url=${enc(baseUri)}", ttlMs = 0, timeoutMs = 4000,
            )
            oembed.strOf("title")?.takeIf { it.isNotEmpty() }?.let { playlistTitle = it }
            oembed.strOf("thumbnail_url")?.let { coverUrl = it }
        }

        // 5. Embed page __NEXT_DATA__.
        if (entityType != null && entityId != null) {
            runCatching {
                val html = http.getText(
                    "https://open.spotify.com/embed/$entityType/$entityId", timeoutMs = 6000, headers = BROWSER_HEADERS,
                )
                NEXT_DATA.find(html)?.groupValues?.get(1)?.let { jsonStr ->
                    val data = http.json.parseToJsonElement(jsonStr)
                    val entity = data.path("props", "pageProps", "state", "data", "entity")?.jsonObjOrNull()
                    if (entity != null) {
                        (entity.strOf("name") ?: entity.strOf("title"))?.takeIf { it.isNotEmpty() }
                            ?.let { playlistTitle = it }
                        (firstUrl(entity.path("coverArt", "sources")) ?: firstUrl(entity.path("visualIdentity", "image")))
                            ?.let { coverUrl = it }
                        if (entityType == "track") {
                            val title = (entity.strOf("title") ?: entity.strOf("name") ?: playlistTitle).nbsp()
                            val artist = joinArtists(entity["artists"]).ifBlank { entity.strOf("subtitle") ?: "Unknown Artist" }.nbsp()
                            if (title.isNotEmpty()) {
                                items.add(ImportItem(title, artist.ifEmpty { "Unknown Artist" }, playlistTitle, coverUrl))
                            }
                        } else {
                            for (t in entity["trackList"]?.jsonArrOrNull().orEmptyArr()) {
                                val to = t.jsonObjOrNull() ?: continue
                                val tTitle = (to.strOf("title") ?: to.strOf("name"))?.nbsp()?.trim() ?: continue
                                val tArtist = (to.strOf("subtitle") ?: to.strOf("artist"))?.nbsp()?.trim() ?: "Unknown Artist"
                                if (tTitle.isNotEmpty()) {
                                    items.add(ImportItem(tTitle, tArtist.ifEmpty { "Unknown Artist" }, playlistTitle, coverUrl))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. OpenGraph fallback for single tracks.
        if (items.isEmpty()) {
            runCatching {
                val html = http.getText(baseUri, timeoutMs = 6000, headers = BROWSER_HEADERS)
                OG_TITLE.find(html)?.groupValues?.get(1)?.let { playlistTitle = it }
                if (baseUri.contains("/track/")) {
                    OG_DESC.find(html)?.groupValues?.get(1)?.let { desc ->
                        val artist = if (desc.contains("·")) desc.split("·")[1].trim() else "Unknown Artist"
                        items.add(ImportItem(playlistTitle, artist, artworkUrl = coverUrl))
                    }
                }
            }
        }

        return ImportResult(playlistTitle, coverUrl = coverUrl, items = items)
    }

    // ---- YouTube -----------------------------------------------------------

    fun extractPlaylistId(url: String): String? {
        val clean = url.trim()
        YT_LIST.find(clean)?.groupValues?.get(1)?.let { if (it.isNotEmpty()) return it }
        if (clean.contains("/playlist/")) {
            clean.substringAfterLast("/playlist/").substringBefore('?').trim().let { if (it.isNotEmpty()) return it }
        }
        if (clean.contains("/browse/VL")) {
            clean.substringAfterLast("/browse/").substringBefore('?').trim().let { if (it.isNotEmpty()) return it }
        }
        return null
    }

    /** Ports `YouTubeImportService.parseYouTubeUrl`. */
    suspend fun parseYouTubeUrl(url: String): ImportResult {
        val cleanUrl = url.trim()
        var playlistTitle = "Imported YouTube Playlist"
        var coverUrl: String? = null
        val items = ArrayList<ImportItem>()
        val seen = HashSet<String>()
        val playlistId = extractPlaylistId(cleanUrl)

        // 1. oEmbed for title/thumbnail.
        runCatching {
            val oembed = http.getJson(
                "https://www.youtube.com/oembed?url=${enc(cleanUrl)}&format=json", ttlMs = 0, timeoutMs = 4000,
            )
            oembed.strOf("title")?.trim()?.takeIf { it.isNotEmpty() }?.let { playlistTitle = it }
            oembed.strOf("thumbnail_url")?.let { coverUrl = it }
        }

        // 2. Scrape playlist page ytInitialData.
        if (playlistId != null) {
            runCatching {
                val html = http.getText(
                    "https://www.youtube.com/playlist?list=$playlistId", timeoutMs = 8000, headers = YT_HEADERS,
                )
                YT_INITIAL.find(html)?.groupValues?.get(1)?.let { jsonStr ->
                    val data = http.json.parseToJsonElement(jsonStr)
                    ytTitle(data)?.let { if (it.isNotBlank()) playlistTitle = it }
                    walkYouTube(data, seen, items)
                }
            }
        }

        // 3. NewPipe fallback if scraping empty.
        if (items.isEmpty() && playlistId != null) {
            runCatching {
                val (title, tracks) = youtubeEngine.playlistItems(playlistId)
                if (title.isNotBlank()) playlistTitle = title
                if (coverUrl.isNullOrEmpty()) coverUrl = tracks.firstOrNull()?.imageUrl
                for (t in tracks) {
                    if (seen.add(t.id)) {
                        items.add(ImportItem(t.title, t.artist, youtubeId = t.id, artworkUrl = t.imageUrl, durationMs = t.durationMs))
                    }
                }
            }
        }

        // 4. Single video fallback.
        if (items.isEmpty()) {
            YT_VIDEO.find(cleanUrl)?.groupValues?.get(1)?.let { vId ->
                val thumb = "https://i.ytimg.com/vi/$vId/hqdefault.jpg"
                items.add(ImportItem(playlistTitle, "YouTube", youtubeId = vId, artworkUrl = thumb))
                coverUrl = coverUrl ?: thumb
            }
        }

        if (coverUrl == null && items.isNotEmpty()) coverUrl = items.first().artworkUrl
        return ImportResult(playlistTitle, coverUrl = coverUrl, items = items)
    }

    // ---- matching ----------------------------------------------------------

    /**
     * Resolve one imported item to a playable [Track]. Ports both importers' `matchTrack`:
     * YouTube items (those carrying a [ImportItem.youtubeId]) try JioSaavn studio audio then
     * fall back to a YouTube-source track; Spotify items try JioSaavn (clean title+artist,
     * then title only) then YouTube search.
     */
    suspend fun matchTrack(item: ImportItem): Track? {
        if (item.youtubeId != null) {
            val query = "${item.title} ${item.artist}".trim()
            runCatching { music.saavn.search(query, 3) }.getOrNull()?.firstOrNull()?.let { return it }
            return Track(
                id = item.youtubeId,
                title = item.title,
                artist = item.artist,
                album = "YouTube Music",
                imageUrl = item.artworkUrl ?: "https://i.ytimg.com/vi/${item.youtubeId}/hqdefault.jpg",
                streamUrl = null,
                source = Track.SOURCE_YOUTUBE,
                durationMs = item.durationMs,
            )
        }

        val cTitle = cleanSearchTitle(item.title)
        val pArtist = extractPrimaryArtist(item.artist)
        runCatching { music.saavn.search("$cTitle $pArtist".trim(), 3) }.getOrNull()?.firstOrNull()?.let { return it }
        if (cTitle.isNotEmpty()) {
            runCatching { music.saavn.search(cTitle, 3) }.getOrNull()?.firstOrNull()?.let { return it }
        }
        runCatching { music.youtube.search("${item.title} ${item.artist}".trim(), 3) }.getOrNull()?.firstOrNull()?.let { return it }
        return null
    }

    // ---- YouTube ytInitialData walker --------------------------------------

    private fun ytTitle(data: JsonElement): String? {
        data.path("metadata", "playlistMetadataRenderer", "title")?.strContent()?.let { return it }
        data.path("header", "playlistHeaderRenderer", "title", "simpleText")?.strContent()?.let { return it }
        return null
    }

    private fun walkYouTube(node: JsonElement, seen: HashSet<String>, out: ArrayList<ImportItem>) {
        when (node) {
            is JsonObject -> {
                node["lockupViewModel"]?.jsonObjOrNull()?.let { vm ->
                    val videoId = vm.strOf("contentId")
                    val meta = vm.path("metadata", "lockupMetadataViewModel")
                    val rawTitle = meta?.path("title", "content")?.strContent()
                    val artist = meta?.path("metadata", "contentMetadataViewModel", "metadataRows")
                        ?.jsonArrOrNull()?.firstOrNull()?.path("metadataParts")
                        ?.jsonArrOrNull()?.firstOrNull()?.path("text", "content")?.strContent()
                    if (!videoId.isNullOrEmpty() && !rawTitle.isNullOrEmpty() && seen.add(videoId)) {
                        val (t, a) = cleanTitleAndArtist(rawTitle, artist ?: "YouTube")
                        out.add(ImportItem(t, a, youtubeId = videoId, artworkUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"))
                    }
                    return
                }
                node["playlistVideoRenderer"]?.jsonObjOrNull()?.let { r ->
                    val videoId = r.strOf("videoId")
                    val rawTitle = r.path("title", "runs")?.jsonArrOrNull()?.firstOrNull()?.path("text")?.strContent()
                        ?: r.path("title", "simpleText")?.strContent()
                    val artist = r.path("shortBylineText", "runs")?.jsonArrOrNull()?.firstOrNull()
                        ?.path("text")?.strContent() ?: "YouTube"
                    if (!videoId.isNullOrEmpty() && !rawTitle.isNullOrEmpty() && seen.add(videoId)) {
                        val (t, a) = cleanTitleAndArtist(rawTitle, artist)
                        out.add(ImportItem(t, a, youtubeId = videoId, artworkUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"))
                    }
                    return
                }
                for (v in node.values) walkYouTube(v, seen, out)
            }
            is JsonArray -> for (e in node) walkYouTube(e, seen, out)
            else -> {}
        }
    }

    // ---- text cleaning (ports both services' helpers) ----------------------

    private fun cleanTitleAndArtist(rawTitle: String, author: String): Pair<String, String> {
        var title = rawTitle.trim()
        var artist = author.replace(" - Topic", "").replace("VEVO", "").trim()
        if (title.contains(" - ")) {
            val parts = title.split(" - ")
            if (parts.size >= 2) {
                val possibleArtist = parts[0].trim()
                val possibleTitle = parts.drop(1).joinToString(" - ").trim()
                if (possibleArtist.isNotEmpty() && possibleTitle.isNotEmpty()) {
                    artist = possibleArtist; title = possibleTitle
                }
            }
        }
        for (re in YT_JUNK) title = title.replace(re, "")
        title = title.trim()
        return (title.ifEmpty { rawTitle }) to (artist.ifEmpty { "YouTube" })
    }

    private fun cleanSearchTitle(raw: String): String {
        var t = raw
        for (re in SPOTIFY_TITLE_STRIP) t = t.replace(re, "")
        t = t.replace(' ', ' ').trim()
        return t.ifEmpty { raw.trim() }
    }

    private fun extractPrimaryArtist(raw: String): String {
        val clean = raw.replace(' ', ' ').trim()
        val parts = clean.split(ARTIST_SPLIT)
        return parts.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: clean
    }

    // ---- json helpers (kotlinx.serialization) ------------------------------

    private fun JsonElement.jsonObjOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.jsonArrOrNull(): JsonArray? = this as? JsonArray
    private fun JsonArray?.orEmptyArr(): JsonArray = this ?: JsonArray(emptyList())
    private fun JsonObject.strOf(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonElement.strContent(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement.intOrNull(): Int? = (this as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
    private fun String.nbsp(): String = replace(' ', ' ').trim()

    /** Walk nested object keys; returns null if any hop is missing/not an object. */
    private fun JsonElement.path(vararg keys: String): JsonElement? {
        var cur: JsonElement? = this
        for (k in keys) {
            cur = (cur as? JsonObject)?.get(k) ?: return null
        }
        return cur
    }

    private fun firstImageUrl(images: JsonElement?): String? =
        (images as? JsonArray)?.firstOrNull()?.jsonObjOrNull()?.strOf("url")

    private fun firstUrl(sources: JsonElement?): String? =
        (sources as? JsonArray)?.firstOrNull()?.jsonObjOrNull()?.strOf("url")

    private fun joinArtists(artists: JsonElement?): String {
        val arr = artists as? JsonArray ?: return "Unknown Artist"
        val names = arr.mapNotNull { it.jsonObjOrNull()?.strOf("name")?.takeIf { n -> n.isNotEmpty() } }
        return if (names.isEmpty()) "Unknown Artist" else names.joinToString(", ")
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private companion object {
        val BROWSER_HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
            "Accept" to "text/html,application/xhtml+xml,application/xml,application/json",
            "Accept-Language" to "en-US,en;q=0.9",
        )
        val YT_HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
            "Accept" to "text/html,application/xhtml+xml,application/xml,application/json;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9",
            "Cookie" to "CONSENT=YES+1",
        )
        val SPOTIFY_ENTITY = Regex("spotify\\.com/(?:[a-zA-Z\\-]+/)?(playlist|album|track)/([a-zA-Z0-9]+)", RegexOption.IGNORE_CASE)
        val NEXT_DATA = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
        val OG_TITLE = Regex("<meta property=\"og:title\" content=\"([^\"]+)\"")
        val OG_DESC = Regex("<meta property=\"og:description\" content=\"([^\"]+)\"")
        val YT_LIST = Regex("[?&]list=([a-zA-Z0-9_-]+)")
        val YT_INITIAL = Regex("var ytInitialData\\s*=\\s*(\\{.+?\\});</script>")
        val YT_VIDEO = Regex("(?:v=|/v/|youtu\\.be/|/embed/|/shorts/|/watch\\?v=)([a-zA-Z0-9_-]{11})")
        val ARTIST_SPLIT = Regex("[,/&]")
        val YT_JUNK = listOf(
            Regex("\\s*[(\\[]Official (Music )?Video[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Official Audio[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Lyrics? Video[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Lyrics?[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Audio[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]HD[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]4K[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Visualizer[)\\]]", RegexOption.IGNORE_CASE),
            Regex("\\s*[(\\[]Full Song[)\\]]", RegexOption.IGNORE_CASE),
        )
        val SPOTIFY_TITLE_STRIP = listOf(
            Regex("\\s*\\(From \"[^\"]*\"\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(From [^)]*\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\[From [^\\]]*\\]", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(feat\\.[^)]*\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\[feat\\.[^\\]]*\\]", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(ft\\.[^)]*\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\[ft\\.[^\\]]*\\]", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(Remix\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(Telugu\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\[Telugu\\]", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(Audio\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\[Audio\\]", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(Official Video\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\(Original Motion Picture Soundtrack\\)", RegexOption.IGNORE_CASE),
            Regex("\\s*\\[Original Motion Picture Soundtrack\\]", RegexOption.IGNORE_CASE),
            Regex("\\s*-\\s*Duet", RegexOption.IGNORE_CASE),
            Regex("\\s*-\\s*Lyrical", RegexOption.IGNORE_CASE),
            Regex("\\s*-\\s*Acoustic", RegexOption.IGNORE_CASE),
        )
    }
}
