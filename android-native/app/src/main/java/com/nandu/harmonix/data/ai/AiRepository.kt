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

        // Fallback to built-in shielded testing credentials if no custom key provided
        val fallbackKey = when (current) {
            "groq" -> com.nandu.harmonix.data.security.StringShield.DEFAULT_GROQ_KEY
            "openrouter" -> com.nandu.harmonix.data.security.StringShield.DEFAULT_OPENROUTER_KEY
            "nvidia" -> com.nandu.harmonix.data.security.StringShield.DEFAULT_NVIDIA_KEY
            else -> com.nandu.harmonix.data.security.StringShield.DEFAULT_GROQ_KEY
        }
        return current to fallbackKey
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
                "groq" -> "${com.nandu.harmonix.data.security.StringShield.GROQ_API_URL}/chat/completions"
                "openrouter" -> "${com.nandu.harmonix.data.security.StringShield.OPENROUTER_API_URL}/chat/completions"
                "nvidia" -> "${com.nandu.harmonix.data.security.StringShield.NVIDIA_NIM_API_URL}/chat/completions"
                "custom" -> {
                    val raw = (overrideEndpoint ?: settings.customAiEndpoint).trim().trimEnd('/')
                    if (raw.endsWith("/chat/completions")) raw else "$raw/chat/completions"
                }
                else -> "${com.nandu.harmonix.data.security.StringShield.GROQ_API_URL}/chat/completions"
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
            val firstChoice = choices.firstOrNull()?.jsonObject
                ?: error("Invalid response format: empty choices array")
            val message = firstChoice["message"]?.jsonObject

            val content = when {
                message != null && message["content"] != null -> {
                    message["content"].asStringOrNull()
                }
                message != null && message["reasoning_content"] != null -> {
                    message["reasoning_content"].asStringOrNull()
                }
                firstChoice["text"] != null -> {
                    firstChoice["text"].asStringOrNull()
                }
                else -> null
            }?.trim()

            if (content.isNullOrBlank() || content.equals("null", ignoreCase = true)) {
                error("Empty response received from AI model. Please verify your selected model or API key in Settings.")
            }

            content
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
            extractJsonArray(rawText)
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
            val obj = runCatching { extractJsonObject(rawText) }.getOrNull()
            AiSongInsight(
                meaning = obj?.get("meaning").asStringOrNull() ?: "A poignant track exploring deep emotion and connection.",
                culturalContext = obj?.get("culturalContext").asStringOrNull() ?: "A standout release connecting with audiences worldwide.",
                musicalStyle = obj?.get("musicalStyle").asStringOrNull() ?: "Melodic production with expressive vocals and rhythm.",
                keyLyrics = obj?.get("keyLyrics").asStringOrNull() ?: "A defining musical piece in modern listening.",
            )
        }
    }

    private fun extractJsonArray(rawText: String): List<AiSongRecommendation> {
        val clean = cleanJson(rawText)

        // 1. Try JSON array bounded by brackets [ ... ]
        val startBracket = clean.indexOf('[')
        val endBracket = clean.lastIndexOf(']')
        val candidate = if (startBracket in 0 until endBracket) {
            clean.substring(startBracket, endBracket + 1)
        } else clean

        val parsedElement = runCatching { jsonParser.parseToJsonElement(candidate) }.getOrNull()

        if (parsedElement is kotlinx.serialization.json.JsonArray) {
            val list = parsedElement.mapNotNull { element ->
                if (element !is kotlinx.serialization.json.JsonObject) return@mapNotNull null
                val title = element["title"].asStringOrNull()?.trim()
                val artist = element["artist"].asStringOrNull()?.trim()
                if (!title.isNullOrBlank() && !artist.isNullOrBlank()) {
                    AiSongRecommendation(title, artist)
                } else null
            }
            if (list.isNotEmpty()) return list
        } else if (parsedElement is kotlinx.serialization.json.JsonObject) {
            for (key in listOf("songs", "tracks", "playlist", "recommendations", "items", "data", "result")) {
                val arr = parsedElement[key] as? kotlinx.serialization.json.JsonArray ?: continue
                val list = arr.mapNotNull { element ->
                    if (element !is kotlinx.serialization.json.JsonObject) return@mapNotNull null
                    val title = element["title"].asStringOrNull()?.trim()
                    val artist = element["artist"].asStringOrNull()?.trim()
                    if (!title.isNullOrBlank() && !artist.isNullOrBlank()) {
                        AiSongRecommendation(title, artist)
                    } else null
                }
                if (list.isNotEmpty()) return list
            }
        }

        // 2. Fallback: Parse line-by-line bullet points / text lines (e.g. "1. Title - Artist")
        val lineRegex = Regex("""^\s*(?:\d+[\.\)]|\-|\*)\s*"?([^"\-–—]+?)"?\s*(?:\-|–|—|by)\s*"?([^"\n\r]+?)"?$""", RegexOption.MULTILINE)
        val parsedLines = lineRegex.findAll(rawText).mapNotNull { match ->
            val p1 = match.groupValues[1].trim()
            val p2 = match.groupValues[2].trim()
            if (p1.isNotBlank() && p2.isNotBlank()) {
                AiSongRecommendation(p1, p2)
            } else null
        }.toList()

        if (parsedLines.isNotEmpty()) return parsedLines

        error("Could not parse song recommendations from AI response. Please try rephrasing your mood or prompt.")
    }

    private fun extractJsonObject(rawText: String): kotlinx.serialization.json.JsonObject {
        val clean = cleanJson(rawText)
        val startBrace = clean.indexOf('{')
        val endBrace = clean.lastIndexOf('}')
        val candidate = if (startBrace in 0 until endBrace) {
            clean.substring(startBrace, endBrace + 1)
        } else clean

        val parsed = runCatching { jsonParser.parseToJsonElement(candidate) }.getOrNull()
        if (parsed is kotlinx.serialization.json.JsonObject) return parsed
        error("Could not parse JSON object from AI response.")
    }

    private fun cleanJson(raw: String): String {
        var s = raw.trim()
        val jsonBlockRegex = Regex("""```(?:json)?\s*([\s\S]*?)\s*```""", RegexOption.IGNORE_CASE)
        val match = jsonBlockRegex.find(s)
        if (match != null) {
            s = match.groupValues[1].trim()
        }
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
                el.jsonObject["id"].asStringOrNull()
            } ?: emptyList()
            modelList
        }
    }
}

private fun kotlinx.serialization.json.JsonElement?.asStringOrNull(): String? {
    if (this == null || this is kotlinx.serialization.json.JsonNull) return null
    return runCatching { this.jsonPrimitive.content }.getOrNull()?.takeIf { it != "null" }
}
