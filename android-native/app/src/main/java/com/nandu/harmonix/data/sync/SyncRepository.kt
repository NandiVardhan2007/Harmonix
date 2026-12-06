package com.nandu.harmonix.data.sync

import android.content.Context
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.data.auth.AuthRepository
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.source.HistoryRepository
import com.nandu.harmonix.data.source.LibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class SyncPreview(val revision: Long, val doc: JsonObject)
class SyncConflictException(message: String) : IllegalStateException(message)

@Singleton
class SyncRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val auth: AuthRepository,
    private val library: LibraryRepository,
    private val history: HistoryRepository,
    private val settings: SettingsRepository,
) {
    private val prefs = context.getSharedPreferences("harmonix_sync_meta", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    private val apiBase = BuildConfig.HARMONIX_API_URL.trimEnd('/')
    private val keys = listOf("userName", "userCountry", "fontStyle", "appAccentIndex", "streamingQuality", "downloadQuality", "audioNormalization", "crossfadeDuration", "gaplessPlayback", "dataSaverMode", "offlineMode", "dynamicArtworkTheme", "lyricsAlignment", "lyricsTranslateLang")

    fun isEnabled() = prefs.getBoolean("enabled", false)
    fun setEnabled(value: Boolean) { prefs.edit().putBoolean("enabled", value).apply() }

    suspend fun preview(): SyncPreview {
        require(isEnabled()) { "Enable cloud sync first" }
        val cloudResponse = json.parseToJsonElement(request("GET", "/api/v1/library")).jsonObject
        val revision = cloudResponse["revision"]?.jsonPrimitive?.longOrNull ?: 0L
        val cloud = cloudResponse["doc"]?.jsonObject ?: emptyDoc()
        val local = localDocument()
        return SyncPreview(revision, merge(local, cloud))
    }

    suspend fun apply(preview: SyncPreview) {
        require(isEnabled()) { "Enable cloud sync first" }
        val body = buildJsonObject { put("baseRevision", preview.revision); put("doc", preview.doc) }.toString()
        val (status, responseBody) = requestRaw("PUT", "/api/v1/library", body)
        val response = runCatching { json.parseToJsonElement(responseBody).jsonObject }.getOrDefault(buildJsonObject {})
        if (status == 409) throw SyncConflictException("Cloud library changed. Preview again before applying.")
        if (status !in 200..299) throw IllegalStateException("Cloud sync failed ($status)")
        applyLocally(preview.doc)
    }

    suspend fun exportAccount(): String = request("GET", "/api/v1/me/export")
    suspend fun deleteAccount() { request("DELETE", "/api/v1/me") }

    private suspend fun localDocument(): JsonObject {
        val now = Instant.now().toString()
        val state = settings.settings.first()
        val likes = library.liked.value
        val likeIds = likes.map { "${it.id}|${it.source}" }.toSet()
        val oldLikeIds = prefs.getStringSet("likeIds", emptySet()).orEmpty()
        val likeTimes = readTimes("likeTimes")
        (likeIds - oldLikeIds).forEach { likeTimes[it] = now }
        val tombstones = readTombstones().toMutableList()
        (oldLikeIds - likeIds).forEach { key ->
            val parts = key.split('|', limit = 2)
            tombstones += tombstone("like", parts[0], parts.getOrElse(1) { "" }, "", now)
        }
        prefs.edit().putStringSet("likeIds", likeIds).putString("likeTimes", json.encodeToString(likeTimes)).apply()

        val playlists = library.playlists.value
        val playlistIds = playlists.map { it.id }.toSet()
        val oldPlaylistIds = prefs.getStringSet("playlistIds", emptySet()).orEmpty()
        val playlistTimes = readTimes("playlistTimes")
        (playlistIds - oldPlaylistIds).forEach { playlistTimes[it] = now }
        (oldPlaylistIds - playlistIds).forEach { tombstones += tombstone("playlist", it, "", "", now) }
        prefs.edit().putStringSet("playlistIds", playlistIds).putString("playlistTimes", json.encodeToString(playlistTimes)).apply()

        val memberIds = playlists.flatMap { p -> p.tracks.map { "${p.id}|${it.id}|${it.source}" } }.toSet()
        val oldMemberIds = prefs.getStringSet("memberIds", emptySet()).orEmpty()
        val memberTimes = readTimes("memberTimes")
        (memberIds - oldMemberIds).forEach { memberTimes[it] = now }
        (oldMemberIds - memberIds).forEach { key ->
            val parts = key.split('|', limit = 3)
            if (parts.size == 3) tombstones += tombstone("playlist_track", parts[1], parts[2], parts[0], now)
        }
        prefs.edit().putStringSet("memberIds", memberIds).putString("memberTimes", json.encodeToString(memberTimes)).apply()

        val currentHistory = history.history.value
        val historyIds = currentHistory.map { "${it.id}|${it.source}" }.toSet()
        val oldHistoryIds = prefs.getStringSet("historyIds", emptySet()).orEmpty()
        val historyTimes = readTimes("historyTimes")
        (historyIds - oldHistoryIds).forEach { historyTimes[it] = now }
        prefs.edit().putStringSet("historyIds", historyIds).putString("historyTimes", json.encodeToString(historyTimes)).apply()

        val prefTimes = readTimes("prefTimes")
        val preferenceElements = mutableMapOf<String, JsonElement>()
        for (key in keys) {
            val value = settingValue(state, key)
            val raw = value.toString()
            if (prefs.getString("pref:$key", null) != raw) prefTimes[key] = now
            prefs.edit().putString("pref:$key", raw).apply()
            preferenceElements[key] = buildJsonObject { put("value", value); put("updatedAt", prefTimes[key] ?: now) }
        }
        prefs.edit().putString("prefTimes", json.encodeToString(prefTimes)).apply()

        val likeRecords = JsonArray(likes.map { track ->
            buildJsonObject { put("track", json.encodeToJsonElement(track)); put("updatedAt", likeTimes["${track.id}|${track.source}"] ?: now) }
        })
        val playlistRecords = JsonArray(playlists.map { playlist ->
            buildJsonObject {
                put("id", playlist.id); put("name", playlist.name); put("description", playlist.description)
                playlist.coverUrl?.let { put("coverUrl", it) }
                put("createdAt", Instant.ofEpochMilli(playlist.createdAt).toString())
                put("updatedAt", playlistTimes[playlist.id] ?: Instant.ofEpochMilli(playlist.createdAt).toString())
                put("tracks", JsonArray(playlist.tracks.map { track ->
                    val member = "${playlist.id}|${track.id}|${track.source}"
                    buildJsonObject { json.encodeToJsonElement(track).jsonObject.forEach { (k, v) -> put(k, v) }; put("addedAt", memberTimes[member] ?: now) }
                }))
            }
        })
        val historyRecords = JsonArray(currentHistory.map { track ->
            buildJsonObject { json.encodeToJsonElement(track).jsonObject.forEach { (k, v) -> put(k, v) }; put("playedAt", historyTimes["${track.id}|${track.source}"] ?: now) }
        })
        val uniqueTombstones = tombstones.distinctBy { "${it["type"]}|${it["playlistId"]}|${it["id"]}|${it["source"]}" }
        prefs.edit().putString("tombstones", JsonArray(uniqueTombstones).toString()).apply()
        return buildJsonObject {
            put("version", 1); put("likes", likeRecords); put("playlists", playlistRecords); put("history", historyRecords)
            put("preferences", JsonObject(preferenceElements)); put("tombstones", JsonArray(uniqueTombstones))
        }
    }

    private fun merge(local: JsonObject, cloud: JsonObject): JsonObject {
        fun stamp(value: JsonElement?) = runCatching { Instant.parse(value?.jsonPrimitive?.contentOrNull).toEpochMilli() }.getOrDefault(0L)
        fun array(doc: JsonObject, key: String) = doc[key]?.jsonArray?.toList().orEmpty()
        fun key(item: JsonElement) = "${item.jsonObject["id"]?.jsonPrimitive?.contentOrNull}|${item.jsonObject["source"]?.jsonPrimitive?.contentOrNull ?: "saavn"}"
        val tombstones = (array(local, "tombstones") + array(cloud, "tombstones")).groupBy { it.jsonObject["type"]?.jsonPrimitive?.content + "|" + it.jsonObject["playlistId"]?.jsonPrimitive?.contentOrNull + "|" + it.jsonObject["id"]?.jsonPrimitive?.content + "|" + it.jsonObject["source"]?.jsonPrimitive?.contentOrNull }
            .values.map { group -> group.maxBy { stamp(it.jsonObject["deletedAt"]) } }
        val deleted = tombstones.associateBy { t -> "${t.jsonObject["type"]?.jsonPrimitive?.content}|${t.jsonObject["playlistId"]?.jsonPrimitive?.contentOrNull.orEmpty()}|${t.jsonObject["id"]?.jsonPrimitive?.content}|${t.jsonObject["source"]?.jsonPrimitive?.contentOrNull.orEmpty()}" }

        val likeMap = (array(local, "likes") + array(cloud, "likes")).groupBy { key(it.jsonObject["track"] ?: it) }.values.map { g -> g.maxBy { stamp(it.jsonObject["updatedAt"]) } }
        val likes = likeMap.filter { item ->
            val track = item.jsonObject["track"]?.jsonObject ?: item.jsonObject
            val gone = deleted["like||${track["id"]?.jsonPrimitive?.content}|${track["source"]?.jsonPrimitive?.contentOrNull ?: "saavn"}"]
            gone == null || stamp(item.jsonObject["updatedAt"]) > stamp(gone.jsonObject["deletedAt"])
        }
        val history = (array(local, "history") + array(cloud, "history")).distinctBy { "${key(it)}|${it.jsonObject["playedAt"]?.jsonPrimitive?.content}" }.sortedByDescending { stamp(it.jsonObject["playedAt"]) }.take(500)

        val playlistMap = (array(local, "playlists") + array(cloud, "playlists")).groupBy { it.jsonObject["id"]?.jsonPrimitive?.content }.mapNotNull { (id, group) ->
            val meta = group.maxBy { stamp(it.jsonObject["updatedAt"] ?: it.jsonObject["createdAt"]) }.jsonObject
            val gone = deleted["playlist||$id|"]
            if (gone != null && stamp(meta["updatedAt"] ?: meta["createdAt"]) <= stamp(gone.jsonObject["deletedAt"])) return@mapNotNull null
            val tracks = group.flatMap { it.jsonObject["tracks"]?.jsonArray?.toList().orEmpty() }.groupBy(::key).map { (_, items) -> items.maxBy { stamp(it.jsonObject["addedAt"] ?: it.jsonObject["updatedAt"]) } }
                .filter { track -> val removed = deleted["playlist_track|$id|${track.jsonObject["id"]?.jsonPrimitive?.content}|${track.jsonObject["source"]?.jsonPrimitive?.contentOrNull ?: "saavn"}"]; removed == null || stamp(track.jsonObject["addedAt"] ?: track.jsonObject["updatedAt"]) > stamp(removed.jsonObject["deletedAt"]) }
            JsonObject(meta + ("tracks" to JsonArray(tracks)))
        }.sortedByDescending { stamp(it["updatedAt"] ?: it["createdAt"]) }

        val prefKeys = (local["preferences"]?.jsonObject?.keys.orEmpty() + cloud["preferences"]?.jsonObject?.keys.orEmpty()).toSet()
        val preferences = prefKeys.associateWith { name ->
            val l = local["preferences"]?.jsonObject?.get(name)?.jsonObject
            val c = cloud["preferences"]?.jsonObject?.get(name)?.jsonObject
            if (c == null || (l != null && stamp(l["updatedAt"]) > stamp(c["updatedAt"]))) l!! else c
        }.mapValues { JsonObject(it.value) }
        return buildJsonObject { put("version", 1); put("likes", JsonArray(likes)); put("playlists", JsonArray(playlistMap)); put("history", JsonArray(history)); put("preferences", JsonObject(preferences)); put("tombstones", JsonArray(tombstones)) }
    }

    private suspend fun applyLocally(doc: JsonObject) {
        val likes = doc["likes"]?.jsonArray.orEmpty().mapNotNull { item -> runCatching { json.decodeFromJsonElement<Track>(item.jsonObject["track"] ?: item) }.getOrNull() }
        val playlists = doc["playlists"]?.jsonArray.orEmpty().mapNotNull { item -> runCatching {
            val obj = item.jsonObject
            CustomPlaylist(obj["id"]!!.jsonPrimitive.content, obj["name"]!!.jsonPrimitive.content,
                obj["tracks"]?.jsonArray.orEmpty().map { json.decodeFromJsonElement<Track>(JsonObject(it.jsonObject.filterKeys { k -> k !in setOf("addedAt", "updatedAt") })) },
                runCatching { Instant.parse(obj["createdAt"]!!.jsonPrimitive.content).toEpochMilli() }.getOrDefault(System.currentTimeMillis()),
                obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(), obj["coverUrl"]?.jsonPrimitive?.contentOrNull)
        }.getOrNull() }
        library.replaceSyncedData(likes, playlists)
        val recent = doc["history"]?.jsonArray.orEmpty().mapNotNull { item -> runCatching {
            json.decodeFromJsonElement<Track>(JsonObject(item.jsonObject.filterKeys { it != "playedAt" }))
        }.getOrNull() }
        history.restore(recent)
        val pref = doc["preferences"]?.jsonObject.orEmpty()
        fun value(key: String) = pref[key]?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull
        value("userName")?.let { settings.setUserName(it) }; value("userCountry")?.let { settings.setUserCountry(it) }
        value("fontStyle")?.let { settings.setFontStyle(it) }; value("appAccentIndex")?.toIntOrNull()?.let { settings.setAppAccentIndex(it) }
        value("streamingQuality")?.toIntOrNull()?.let { settings.setStreamingQuality(it) }; value("downloadQuality")?.toIntOrNull()?.let { settings.setDownloadQuality(it) }
        value("audioNormalization")?.toBooleanStrictOrNull()?.let { settings.setAudioNormalization(it) }; value("crossfadeDuration")?.toIntOrNull()?.let { settings.setCrossfadeDuration(it) }
        value("gaplessPlayback")?.toBooleanStrictOrNull()?.let { settings.setGaplessPlayback(it) }; value("dataSaverMode")?.toBooleanStrictOrNull()?.let { settings.setDataSaverMode(it) }
        value("offlineMode")?.toBooleanStrictOrNull()?.let { settings.setOfflineMode(it) }; value("dynamicArtworkTheme")?.toBooleanStrictOrNull()?.let { settings.setDynamicArtworkTheme(it) }
        value("lyricsAlignment")?.let { settings.setLyricsAlignment(it) }; value("lyricsTranslateLang")?.let { settings.setLyricsTranslateLang(it) }
        val likeTimes = mutableMapOf<String, String>()
        val likeIds = doc["likes"]?.jsonArray.orEmpty().mapNotNull { item ->
            val track = item.jsonObject["track"]?.jsonObject ?: item.jsonObject
            val id = track["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val source = track["source"]?.jsonPrimitive?.contentOrNull ?: "saavn"
            likeTimes["$id|$source"] = item.jsonObject["updatedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
            "$id|$source"
        }.toSet()
        val playlistTimes = mutableMapOf<String, String>()
        val playlistIds = doc["playlists"]?.jsonArray.orEmpty().mapNotNull { item ->
            val obj = item.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            playlistTimes[id] = obj["updatedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
            id
        }.toSet()
        val memberTimes = mutableMapOf<String, String>()
        val memberIds = doc["playlists"]?.jsonArray.orEmpty().flatMap { item ->
            val obj = item.jsonObject
            val playlistId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@flatMap emptyList()
            obj["tracks"]?.jsonArray.orEmpty().mapNotNull { trackItem ->
                val track = trackItem.jsonObject
                val id = track["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val source = track["source"]?.jsonPrimitive?.contentOrNull ?: "saavn"
                val key = "$playlistId|$id|$source"
                memberTimes[key] = track["addedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
                key
            }
        }.toSet()
        val historyTimes = mutableMapOf<String, String>()
        val historyIds = doc["history"]?.jsonArray.orEmpty().mapNotNull { item ->
            val obj = item.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val source = obj["source"]?.jsonPrimitive?.contentOrNull ?: "saavn"
            historyTimes["$id|$source"] = obj["playedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
            "$id|$source"
        }.toSet()
        val prefTimes = mutableMapOf<String, String>()
        val edit = prefs.edit()
            .putStringSet("likeIds", likeIds).putString("likeTimes", json.encodeToString(likeTimes))
            .putStringSet("playlistIds", playlistIds).putString("playlistTimes", json.encodeToString(playlistTimes))
            .putStringSet("memberIds", memberIds).putString("memberTimes", json.encodeToString(memberTimes))
            .putStringSet("historyIds", historyIds).putString("historyTimes", json.encodeToString(historyTimes))
            .putString("tombstones", doc["tombstones"]?.toString() ?: "[]")
        pref.forEach { (key, entry) ->
            val obj = entry.jsonObject
            prefTimes[key] = obj["updatedAt"]?.jsonPrimitive?.contentOrNull.orEmpty()
            edit.putString("pref:$key", obj["value"]?.toString().orEmpty())
        }
        edit.putString("prefTimes", json.encodeToString(prefTimes)).apply()
    }

    private fun settingValue(s: com.nandu.harmonix.data.settings.SettingsState, key: String): JsonElement = when (key) {
        "userName" -> JsonPrimitive(s.userName); "userCountry" -> JsonPrimitive(s.userCountry); "fontStyle" -> JsonPrimitive(s.fontStyle)
        "appAccentIndex" -> JsonPrimitive(s.appAccentIndex); "streamingQuality" -> JsonPrimitive(s.streamingQuality); "downloadQuality" -> JsonPrimitive(s.downloadQuality)
        "audioNormalization" -> JsonPrimitive(s.audioNormalization); "crossfadeDuration" -> JsonPrimitive(s.crossfadeDuration); "gaplessPlayback" -> JsonPrimitive(s.gaplessPlayback)
        "dataSaverMode" -> JsonPrimitive(s.dataSaverMode); "offlineMode" -> JsonPrimitive(s.offlineMode); "dynamicArtworkTheme" -> JsonPrimitive(s.dynamicArtworkTheme)
        "lyricsAlignment" -> JsonPrimitive(s.lyricsAlignment); else -> JsonPrimitive(s.lyricsTranslateLang)
    }

    private fun readTimes(name: String): MutableMap<String, String> = runCatching { json.decodeFromString<Map<String, String>>(prefs.getString(name, "{}") ?: "{}").toMutableMap() }.getOrDefault(mutableMapOf())
    private fun readTombstones(): List<JsonObject> = runCatching { json.parseToJsonElement(prefs.getString("tombstones", "[]") ?: "[]").jsonArray.map { it.jsonObject } }.getOrDefault(emptyList())
    private fun tombstone(type: String, id: String, source: String, playlistId: String, at: String) = buildJsonObject { put("type", type); put("id", id); put("source", source); put("playlistId", playlistId); put("deletedAt", at) }
    private fun emptyDoc() = buildJsonObject { put("version", 1); put("likes", JsonArray(emptyList())); put("playlists", JsonArray(emptyList())); put("history", JsonArray(emptyList())); put("preferences", JsonObject(emptyMap())); put("tombstones", JsonArray(emptyList())) }

    private suspend fun request(method: String, path: String, body: String? = null): String {
        val (status, raw) = requestRaw(method, path, body)
        if (status !in 200..299) throw IllegalStateException("Harmonix API request failed ($status)")
        return raw
    }
    private suspend fun requestRaw(method: String, path: String, body: String? = null): Pair<Int, String> = withContext(Dispatchers.IO) {
        require(apiBase.startsWith("https://")) { "Harmonix API is not configured" }
        val token = auth.accessToken() ?: throw IllegalStateException("Sign in to use cloud sync")
        val builder = Request.Builder().url(apiBase + path).header("Authorization", "Bearer $token").header("Accept", "application/json")
        val payload = body?.toRequestBody("application/json".toMediaType())
        when (method) { "PUT" -> builder.put(payload ?: "{}".toRequestBody("application/json".toMediaType())); "DELETE" -> builder.delete(); else -> builder.get() }
        http.newCall(builder.build()).execute().use { response -> response.code to response.body?.string().orEmpty() }
    }
}
