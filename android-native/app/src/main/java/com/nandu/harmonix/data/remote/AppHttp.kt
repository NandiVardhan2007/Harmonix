package com.nandu.harmonix.data.remote

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared HTTP client with keep-alive connection pool, tiered clients, OkHttp disk cache,
 * and in-memory response cache for ultra-low latency API communication.
 */
@Singleton
class AppHttp @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val connectionPool = okhttp3.ConnectionPool(48, 5, TimeUnit.MINUTES)

    private val httpCache: Cache? = try {
        val dir = File(context.cacheDir, "http_cache")
        if (!dir.exists()) dir.mkdirs()
        Cache(dir, 64L * 1024 * 1024) // 64 MB disk cache
    } catch (_: Exception) {
        null
    }

    private val baseBuilder: OkHttpClient.Builder = OkHttpClient.Builder()
        .connectionPool(connectionPool)
        .retryOnConnectionFailure(true)
        .apply { if (httpCache != null) cache(httpCache) }

    val client: OkHttpClient = baseBuilder
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private val fastClient: OkHttpClient = baseBuilder
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .callTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private val longClient: OkHttpClient = baseBuilder
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    /** Select pre-allocated client tier sharing the same pool and cache without allocations. */
    fun getClientForTimeout(timeoutMs: Long): OkHttpClient = when {
        timeoutMs <= 2500 -> fastClient
        timeoutMs == DEFAULT_TIMEOUT_MS -> client
        timeoutMs <= 10000 -> longClient
        else -> client.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
    }

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private data class Entry(val data: JsonElement, val timestamp: Long)

    // Shared singleton HTTP cache: concurrently read/written from many IO threads.
    private val cache = ConcurrentHashMap<String, Entry>()

    companion object {
        private const val UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        const val DEFAULT_TTL_MS = 5 * 60 * 1000L
        const val DEFAULT_TIMEOUT_MS = 5000L
        /** Hard cap on cached responses. */
        private const val MAX_CACHE_ENTRIES = 1024
    }

    /** Keep the response cache bounded: purge expired first, then evict oldest if needed. */
    private fun evictIfNeeded() {
        if (cache.size < MAX_CACHE_ENTRIES) return
        val now = System.currentTimeMillis()
        val it = cache.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (now - entry.value.timestamp > DEFAULT_TTL_MS) {
                it.remove()
            }
        }
        if (cache.size < MAX_CACHE_ENTRIES) return
        val overflow = cache.size - MAX_CACHE_ENTRIES + (MAX_CACHE_ENTRIES / 10)
        cache.entries.sortedBy { it.value.timestamp }.take(overflow).forEach { cache.remove(it.key) }
    }

    private fun defaultHeaders(builder: Request.Builder): Request.Builder = builder
        .header("User-Agent", UA)
        .header("Accept", "application/json")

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

        val httpClient = getClientForTimeout(timeoutMs)
        val call = httpClient.newCall(defaultHeaders(Request.Builder().url(url)).get().build())

        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            val body = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            val parsed = json.parseToJsonElement(body)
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
        val httpClient = getClientForTimeout(timeoutMs)
        val call = httpClient.newCall(builder.get().build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            res.body?.string() ?: throw IllegalStateException("Empty body for $url")
        }
    }

    suspend fun getTextAndUrl(
        url: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        headers: Map<String, String> = emptyMap(),
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
        defaultHeaders(builder)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val call = getClientForTimeout(timeoutMs).newCall(builder.get().build())
        call.execute().use { res ->
            val finalUrl = res.request.url.toString()
            val body = res.body?.string() ?: ""
            finalUrl to body
        }
    }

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
        val call = getClientForTimeout(timeoutMs).newCall(builder.post(reqBody).build())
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
        val call = getClientForTimeout(timeoutMs).newCall(builder.post(reqBody).build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException(extractErrorMessage(res, url))
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }

    suspend fun getJsonAuthed(
        url: String,
        bearer: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $bearer")
        headers.forEach { (k, v) -> builder.header(k, v) }
        val call = getClientForTimeout(timeoutMs).newCall(builder.get().build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException(extractErrorMessage(res, url))
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }

    suspend fun deleteJsonAuthed(
        url: String,
        bearer: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): JsonObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $bearer")
        headers.forEach { (k, v) -> builder.header(k, v) }
        val call = getClientForTimeout(timeoutMs).newCall(builder.delete().build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException(extractErrorMessage(res, url))
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }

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
        val call = getClientForTimeout(timeoutMs).newCall(builder.put(reqBody).build())
        call.execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} for $url")
            val respBody = res.body?.string() ?: throw IllegalStateException("Empty body for $url")
            json.parseToJsonElement(respBody).jsonObject
        }
    }
}
