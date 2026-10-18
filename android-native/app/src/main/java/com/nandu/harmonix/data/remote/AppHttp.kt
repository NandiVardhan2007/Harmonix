package com.nandu.harmonix.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared HTTP client with keep-alive connection pool + in-memory response cache.
 * Ported from `lib/services/app_http.dart` (`AppHttp`).
 *
 * Cache is keyed by full URL string with a default 5-minute TTL, exactly as the
 * Flutter version — callers that need short-lived responses (e.g. Saavn
 * generateAuthToken) must pass a small [ttlMs]/short timeout, same as before.
 */
@Singleton
class AppHttp @Inject constructor() {

    private val connectionPool = okhttp3.ConnectionPool(32, 5, TimeUnit.MINUTES)

    private val client = OkHttpClient.Builder()
        .connectionPool(connectionPool)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private data class Entry(val data: JsonElement, val timestamp: Long)

    // Shared singleton HTTP cache: concurrently read/written from many IO threads
    // (search fans out to multiple sources, lyrics/artwork race several providers).
    // Must be a ConcurrentHashMap — a plain HashMap can throw or corrupt its table
    // under parallel put/get.
    private val cache = ConcurrentHashMap<String, Entry>()

    companion object {
        private const val UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        const val DEFAULT_TTL_MS = 5 * 60 * 1000L
        const val DEFAULT_TIMEOUT_MS = 5000L
        /** Hard cap on cached responses so the shared singleton map can't grow forever. */
        private const val MAX_CACHE_ENTRIES = 256
    }

    /** Keep the response cache bounded: when at capacity, drop the oldest entries. */
    private fun evictIfNeeded() {
        if (cache.size < MAX_CACHE_ENTRIES) return
        val overflow = cache.size - MAX_CACHE_ENTRIES + (MAX_CACHE_ENTRIES / 10)
        cache.entries.sortedBy { it.value.timestamp }.take(overflow).forEach { cache.remove(it.key) }
    }

    private fun defaultHeaders(builder: Request.Builder): Request.Builder = builder
        .header("User-Agent", UA)
        .header("Accept", "application/json")
        .header("Connection", "keep-alive")

    /** GET + parse to a [JsonObject]. Throws on non-200 or non-object body. */
    suspend fun getJson(
        url: String,
        ttlMs: Long = DEFAULT_TTL_MS,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject {
        val el = fetch(url, ttlMs, timeoutMs) { it is JsonObject }
        return el.jsonObject
    }

    /** GET + parse to a [JsonArray]. Returns empty array if body is not a list. */
    suspend fun getJsonList(
        url: String,
        ttlMs: Long = DEFAULT_TTL_MS,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonArray {
        return try {
            fetch(url, ttlMs, timeoutMs) { it is JsonArray }.jsonArray
        } catch (_: Exception) {
            JsonArray(emptyList())
        }
    }

    private suspend fun fetch(
        url: String,
        ttlMs: Long,
        timeoutMs: Long,
        cacheableType: (JsonElement) -> Boolean,
    ): JsonElement = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cache[url]?.let { (data, ts) ->
            if (now - ts < ttlMs && cacheableType(data)) return@withContext data
        }

        val httpClient = if (timeoutMs == DEFAULT_TIMEOUT_MS) client else {
            client.newBuilder()
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .build()
        }
        val call = httpClient.newCall(defaultHeaders(Request.Builder().url(url)).get().build())

        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            val body = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            val parsed = json.parseToJsonElement(body)
            // Only cache when the caller actually wants caching (ttlMs > 0). ttlMs = 0
            // callers (Spotify/YouTube scrape, sync, auth-token) must never populate the
            // map, or it leaks their one-shot responses forever.
            if (ttlMs > 0 && cacheableType(parsed)) {
                evictIfNeeded()
                cache[url] = Entry(parsed, now)
            }
            parsed
        }
    }

    /**
     * GET raw text with optional custom headers (used by HTML-scrape import, KuGou lyrics,
     * and the translation providers which need a browser User-Agent and are not cached).
     * Custom [headers] override the defaults (e.g. a browser UA replacing the library UA).
     */
    suspend fun getText(
        url: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        headers: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
        defaultHeaders(builder)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val httpClient = if (timeoutMs == DEFAULT_TIMEOUT_MS) client else {
            client.newBuilder()
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .build()
        }
        val call = httpClient.newCall(builder.get().build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            res.body?.string() ?: throw IllegalStateException("Empty body for $url")
        }
    }

    /**
     * GET raw text following redirects, returning `(finalUrl, body)`. Used by the Spotify
     * importer to resolve shortened `spotify.link` URLs to their canonical
     * `open.spotify.com/<type>/<id>` form before entity-id extraction. OkHttp follows
     * redirects by default, so `res.request.url` is the post-redirect URL.
     */
    suspend fun getTextAndUrl(
        url: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        headers: Map<String, String> = emptyMap(),
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
        defaultHeaders(builder)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val call = client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
            .newCall(builder.get().build())
        call.execute().use { res ->
            val finalUrl = res.request.url.toString()
            val body = res.body?.string() ?: ""
            finalUrl to body
        }
    }

    /**
     * POST an `application/x-www-form-urlencoded` body, returning the parsed [JsonObject].
     * Uncached. Used by the Spotify importer's client-credentials token exchange.
     */
    suspend fun postForm(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
            .header("User-Agent", UA)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val reqBody = body.toRequestBody("application/x-www-form-urlencoded".toMediaType())
        val call = client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
            .newCall(builder.post(reqBody).build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }

    private fun extractErrorMessage(res: okhttp3.Response, url: String): String {
        val errBody = runCatching { res.body?.string() }.getOrNull().orEmpty()
        val detailedMsg = try {
            val errJson = json.parseToJsonElement(errBody).jsonObject
            val errObj = errJson["error"]
            when {
                errObj is JsonObject -> errObj["message"]?.jsonPrimitive?.content
                errObj != null -> errObj.jsonPrimitive.content
                errJson["message"] != null -> errJson["message"]?.jsonPrimitive?.content
                errJson["detail"] != null -> errJson["detail"]?.jsonPrimitive?.content
                else -> errBody.take(200)
            }
        } catch (_: Exception) {
            errBody.take(200)
        }
        val suffix = if (!detailedMsg.isNullOrBlank()) ": $detailedMsg" else " for $url"
        return "HTTP ${res.code}$suffix"
    }

    /**
     * POST a JSON body and return the parsed response as a [JsonObject]. Uncached.
     * Used by the NVIDIA NIM chat-completions call in the lyric transliterator.
     */
    suspend fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json")
        headers.forEach { (k, v) -> builder.header(k, v) }
        val reqBody = body.toRequestBody("application/json".toMediaType())
        val call = client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
            .newCall(builder.post(reqBody).build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException(extractErrorMessage(res, url))
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }

    /**
     * GET with a bearer token, parsed to a [JsonObject]. Uncached — the cloud-sync client
     * must never serve a stale or other-user response from the in-memory cache.
     */
    suspend fun getJsonAuthed(
        url: String,
        bearer: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject = withContext(Dispatchers.IO) {
        val call = client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
            .newCall(
                Request.Builder().url(url)
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer $bearer")
                    .get().build(),
            )
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }

    /**
     * DELETE with a bearer token, parsed to a [JsonObject]. Uncached. Used by delete-account
     * to wipe the user's server-side documents + Firebase auth record via the backend.
     */
    suspend fun deleteJsonAuthed(
        url: String,
        bearer: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject = withContext(Dispatchers.IO) {
        val call = client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
            .newCall(
                Request.Builder().url(url)
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer $bearer")
                    .delete().build(),
            )
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }

    /**
     * PUT a JSON body, parsed to a [JsonObject]. Uncached. Used by the cloud-sync client to
     * upsert the whole-library document.
     */
    suspend fun putJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json")
        headers.forEach { (k, v) -> builder.header(k, v) }
        val reqBody = body.toRequestBody("application/json".toMediaType())
        val call = client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
            .newCall(builder.put(reqBody).build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }
}
