package com.nandu.harmonix.data.ai

import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

data class AiSongRecommendation(
    val title: String,
    val artist: String,
)

data class AiSongInsight(
    val meaning: String,
    val culturalContext: String,
    val musicalStyle: String,
    val keyLyrics: String,
)

/**
 * Repository for AI features supporting Bring-Your-Own-Key (BYOK) across:
 * - Groq (https://api.groq.com/openai/v1)
 * - OpenRouter (https://openrouter.ai/api/v1)
 * - NVIDIA NIM (https://integrate.api.nvidia.com/v1)
 * - Custom OpenAI-compatible endpoints (Ollama, vLLM, LMStudio, etc.)
 */
@Singleton
class AiRepository @Inject constructor(
    private val http: AppHttp,
    private val settingsRepo: SettingsRepository,
) {
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun resolveActiveProvider(
        providerSetting: String,
        groqKey: String,
        openRouterKey: String,
        nimKey: String,
        customKey: String,
        customEndpoint: String,
        overrideProvider: String? = null,
    ): Pair<String, String> {
        val requested = overrideProvider?.lowercase()?.trim()
        if (!requested.isNullOrBlank()) {
            val key = when (requested) {
                "groq" -> groqKey
                "openrouter" -> openRouterKey
                "nvidia" -> nimKey
                "custom" -> customKey
                else -> groqKey
            }.trim()
            return requested to key
        }

        val current = providerSetting.lowercase().trim()
        val currentKey = when (current) {
            "groq" -> groqKey
            "openrouter" -> openRouterKey
            "nvidia" -> nimKey
            "custom" -> customKey
            else -> ""
        }.trim()

        if (currentKey.isNotBlank() || (current == "custom" && customEndpoint.isNotBlank())) {
            return current to currentKey
        }

        // Auto-fallback: use whichever provider the user actually entered credentials for
        if (openRouterKey.isNotBlank()) return "openrouter" to openRouterKey.trim()
        if (groqKey.isNotBlank()) return "groq" to groqKey.trim()
        if (nimKey.isNotBlank()) return "nvidia" to nimKey.trim()
        if (customEndpoint.isNotBlank()) return "custom" to customKey.trim()

        return current to ""
    }

    suspend fun chatCompletion(
        systemPrompt: String,
        userPrompt: String,
        overrideProvider: String? = null,
        overrideKey: String? = null,
        overrideModel: String? = null,
        overrideEndpoint: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsRepo.settings.first()
            val (resolvedProvider, resolvedKey) = resolveActiveProvider(
                providerSetting = settings.aiProvider,
                groqKey = settings.groqKey,
                openRouterKey = settings.openRouterKey,
                nimKey = settings.nimKey,
                customKey = settings.customAiKey,
                customEndpoint = settings.customAiEndpoint,
                overrideProvider = overrideProvider,
            )
            val provider = resolvedProvider
            val apiKey = (overrideKey ?: resolvedKey).trim()

            val defaultModel = when (provider) {
                "groq" -> "openai/gpt-oss-20b"
                "openrouter" -> "nvidia/nemotron-3.5-lightning:free"
                "nvidia" -> "meta/llama-3.2-11b-vision-instruct"
                else -> "openai/gpt-oss-20b"
            }

            val model = (overrideModel?.trim()?.ifBlank { null } ?: when (provider) {
                "groq" -> settings.groqModel.trim().ifBlank { defaultModel }
                "openrouter" -> settings.openRouterModel.trim().ifBlank { defaultModel }
                "nvidia" -> settings.nimModel.trim().ifBlank { defaultModel }
                "custom" -> settings.customAiModel.trim().ifBlank { "default" }
                else -> defaultModel
            }).trim()

            val url = when (provider) {
                "groq" -> "https://api.groq.com/openai/v1/chat/completions"
                "openrouter" -> "https://openrouter.ai/api/v1/chat/completions"
                "nvidia" -> "https://integrate.api.nvidia.com/v1/chat/completions"
                "custom" -> {
                    val raw = (overrideEndpoint ?: settings.customAiEndpoint).trim().trimEnd('/')
                    if (raw.endsWith("/chat/completions")) raw else "$raw/chat/completions"
                }
                else -> "https://api.groq.com/openai/v1/chat/completions"
            }

            if (apiKey.isBlank() && provider != "custom") {
                error("No API key configured for ${provider.uppercase()}. Please enter your API key in Settings > AI Features & Providers.")
            }

            val headers = mutableMapOf<String, String>()
            if (apiKey.isNotBlank()) {
                headers["Authorization"] = "Bearer $apiKey"
            }
            if (provider == "openrouter") {
                headers["HTTP-Referer"] = "https://harmonix.app"
                headers["X-Title"] = "Harmonix"
            }

            val body = buildJsonObject {
                put("model", model)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", userPrompt)
                    })
                })
                put("temperature", 0.7)
                put("max_tokens", 1024)
            }.toString()

            val resp = http.postJson(url, body, headers, timeoutMs = 25_000L)
            val choices = resp["choices"]?.jsonArray
                ?: error("Invalid response format from AI provider: missing choices")
            val message = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
                ?: error("Invalid response format: missing message object")
            val content = message["content"]?.jsonPrimitive?.content
                ?: error("Empty response received from AI model")

            content.trim()
        }
    }


    /**
     * Generate an AI playlist tracklist of 10-15 matching songs given a natural language prompt.
     */
    suspend fun generatePlaylist(prompt: String): Result<List<AiSongRecommendation>> = withContext(Dispatchers.IO) {
        val systemPrompt = """
            You are an expert music curator and DJ for Harmonix music streaming.
            Based on the user's prompt, create a cohesive and engaging playlist of 10 to 15 songs.
            You MUST return ONLY a valid, raw JSON array of objects with keys "title" and "artist".
            Do not include any Markdown ticks (no ```json or ```), commentary, or notes.
            Example:
            [{"title": "Starboy", "artist": "The Weeknd"}, {"title": "After Dark", "artist": "Mr. Kitty"}]
        """.trimIndent()

        val rawResult = chatCompletion(systemPrompt, prompt)
        rawResult.mapCatching { rawText ->
            val clean = cleanJson(rawText)
            val jsonArray = jsonParser.parseToJsonElement(clean).jsonArray
            jsonArray.mapNotNull { element ->
                val obj = element.jsonObject
                val title = obj["title"]?.jsonPrimitive?.content?.trim()
                val artist = obj["artist"]?.jsonPrimitive?.content?.trim()
                if (!title.isNullOrBlank() && !artist.isNullOrBlank()) {
                    AiSongRecommendation(title, artist)
                } else null
            }
        }
    }

    /**
     * Generate deep-dive AI insights into a song (theme, cultural context, musical style, lyric breakdown).
     */
    suspend fun getSongInsights(track: Track): Result<AiSongInsight> = withContext(Dispatchers.IO) {
        val systemPrompt = """
            You are a world-class music critic and musicologist.
            Analyze the requested song and return deep insights in JSON format.
            You MUST return ONLY a valid raw JSON object with exactly the following 4 keys:
            "meaning": A 2-3 sentence overview of the song's meaning and central emotional theme.
            "culturalContext": 2-3 sentences regarding the song's background, creation story, or impact.
            "musicalStyle": 1-2 sentences on the genre, instrumentation, tempo, and vibe.
            "keyLyrics": A memorable lyric or line from this song with a brief 1-sentence interpretation.
            Do not include markdown ticks, intros, or outros.
        """.trimIndent()

        val userPrompt = "Song: \"${track.title}\" by artist: \"${track.artist}\", album: \"${track.album.orEmpty()}\""
        val rawResult = chatCompletion(systemPrompt, userPrompt)

        rawResult.mapCatching { rawText ->
            val clean = cleanJson(rawText)
            val obj = jsonParser.parseToJsonElement(clean).jsonObject
            AiSongInsight(
                meaning = obj["meaning"]?.jsonPrimitive?.content ?: "A poignant track exploring deep emotion and connection.",
                culturalContext = obj["culturalContext"]?.jsonPrimitive?.content ?: "A standout release connecting with audiences worldwide.",
                musicalStyle = obj["musicalStyle"]?.jsonPrimitive?.content ?: "Melodic production with expressive vocals and rhythm.",
                keyLyrics = obj["keyLyrics"]?.jsonPrimitive?.content ?: "A defining musical piece in modern listening.",
            )
        }
    }

    private fun cleanJson(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```json", ignoreCase = true)) {
            s = s.substring(7)
        } else if (s.startsWith("```")) {
            s = s.substring(3)
        }
        if (s.endsWith("```")) {
            s = s.substring(0, s.length - 3)
        }
        return s.trim()
    }

    suspend fun testConnection(
        provider: String,
        apiKey: String,
        model: String,
        endpoint: String? = null,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            val trimmedModel = model.trim().ifBlank {
                when (provider.lowercase()) {
                    "groq" -> "openai/gpt-oss-20b"
                    "openrouter" -> "nvidia/nemotron-3.5-lightning:free"
                    "nvidia" -> "meta/llama-3.2-11b-vision-instruct"
                    else -> "default"
                }
            }

            val url = when (provider.lowercase()) {
                "groq" -> "https://api.groq.com/openai/v1/chat/completions"
                "openrouter" -> "https://openrouter.ai/api/v1/chat/completions"
                "nvidia" -> "https://integrate.api.nvidia.com/v1/chat/completions"
                "custom" -> {
                    val raw = (endpoint ?: "").trim().trimEnd('/')
                    if (raw.endsWith("/chat/completions")) raw else "$raw/chat/completions"
                }
                else -> "https://api.groq.com/openai/v1/chat/completions"
            }

            if (trimmedKey.isBlank() && provider.lowercase() != "custom") {
                error("Please enter an API key first.")
            }

            val headers = mutableMapOf<String, String>()
            if (trimmedKey.isNotBlank()) {
                headers["Authorization"] = "Bearer $trimmedKey"
            }
            if (provider.lowercase() == "openrouter") {
                headers["HTTP-Referer"] = "https://harmonix.app"
                headers["X-Title"] = "Harmonix"
            }

            val body = buildJsonObject {
                put("model", trimmedModel)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "Reply with OK.")
                    })
                })
                put("max_tokens", 8)
            }.toString()

            val start = System.currentTimeMillis()
            http.postJson(url, body, headers = headers, timeoutMs = 12_000L)
            System.currentTimeMillis() - start
        }
    }

    suspend fun fetchAvailableModels(
        provider: String,
        apiKey: String,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim()
            val url = when (provider.lowercase()) {
                "groq" -> "https://api.groq.com/openai/v1/models"
                "openrouter" -> "https://openrouter.ai/api/v1/models"
                "nvidia" -> "https://integrate.api.nvidia.com/v1/models"
                else -> return@runCatching emptyList()
            }
            val headers = mutableMapOf<String, String>()
            if (key.isNotBlank()) headers["Authorization"] = "Bearer $key"
            if (provider.lowercase() == "openrouter") {
                headers["HTTP-Referer"] = "https://harmonix.app"
                headers["X-Title"] = "Harmonix"
            }
            val raw = http.getText(url, timeoutMs = 10_000L, headers = headers)
            val jsonEl = jsonParser.parseToJsonElement(raw)
            val dataArray = jsonEl.jsonObject["data"]?.jsonArray
            val modelList: List<String> = dataArray?.mapNotNull { el ->
                runCatching { el.jsonObject["id"]?.jsonPrimitive?.content }.getOrNull()
            } ?: emptyList()
            modelList
        }
    }
}
