package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.remote.AppHttp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * NVIDIA NIM key + model config. Ported from Dart `NerConfig`. The key defaults EMPTY —
 * build-time injection (`NER_API_KEY`) or the in-app setting supplies it. With no key the
 * LLM tier is skipped and the keyless Google/InputTools/MyMemory fallbacks handle everything.
 */
object NerConfig {
    const val DEFAULT_MODEL = "meta/llama-3.2-11b-vision-instruct"
    const val BASE_URL = "https://integrate.api.nvidia.com/v1"
    // No hardcoded key in source — mirrors the empty effective default in Flutter.
    const val BUILD_API_KEY = ""
}

/** Translator contract used by the lyrics UI. Ported from Dart `Translator`. */
interface Translator {
    val isConfigured: Boolean
    suspend fun translate(text: String, to: String): String
}

/**
 * Hybrid phonetic transliterator (sing-along pronunciation in native scripts).
 * Direct port of `HybridTranslator`. Tries, in order:
 * 1. NVIDIA NIM chat-completions (only if [apiKey] set) — phonetic sing-along prompt.
 * 2. Google Translate dict-chrome-ex client (translation + romanization).
 * 3. Google Input Tools (English → Indic script transliteration).
 * 4. Android Translate client fallback.
 * 5. MyMemory translation API.
 * Returns the original text if every tier fails. Results cached per (lang, text).
 */
class HybridTranslator(
    private val http: AppHttp,
    private val apiKey: String = NerConfig.BUILD_API_KEY,
    private val model: String = NerConfig.DEFAULT_MODEL,
    private val baseUrl: String = NerConfig.BASE_URL,
) : Translator {

    override val isConfigured: Boolean = true

    override suspend fun translate(text: String, to: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return text

        val baseLang = to.replace("_phonetic", "").lowercase().trim()
        // "xx_phonetic" = sing-along romanization (Latin pronunciation); bare "xx" = translate
        // the MEANING into that language. The transliteration tiers (LLM + the Google
        // romanization branch) only run in phonetic mode — otherwise a language choice was
        // being ignored and every target collapsed to romanized/English-looking text.
        val phonetic = to.contains("_phonetic")
        val cacheKey = "$baseLang${if (phonetic) "_ph" else ""}::$trimmed".lowercase()
        cache[cacheKey]?.let { return it }

        val langTarget = LANG_NAMES[baseLang] ?: baseLang

        // 1. LLM translation / transliteration (when an API key is configured).
        if (apiKey.isNotEmpty()) {
            runCatching {
                val prompt = if (phonetic) {
                    "You are an expert song lyric and speech transliterator for Harmonix Music. " +
                        "Transliterate the following text phonetically into $langTarget pronunciation " +
                        "so the listener can sing along or speak with the EXACT pronunciation. " +
                        "Do NOT explain or add notes. Output ONLY the $langTarget transliterated line:"
                } else {
                    "You are an expert lyric and speech translator for Harmonix Music. " +
                        "Translate the following text meaning accurately into $langTarget. " +
                        "Preserve poetic feeling, tone, and emotional nuance. " +
                        "Do NOT explain or add notes. Output ONLY the $langTarget translation line:"
                }

                val body = buildJsonObject {
                    put("model", model)
                    put("messages", JsonArray(listOf(
                        buildJsonObject { put("role", "system"); put("content", prompt) },
                        buildJsonObject { put("role", "user"); put("content", trimmed) },
                    )))
                    put("temperature", 0.2)
                    put("max_tokens", 256)
                }.toString()

                val data = http.postJson(
                    "$baseUrl/chat/completions",
                    body,
                    headers = mapOf(
                        "Authorization" to "Bearer $apiKey",
                        "HTTP-Referer" to "https://harmonix.app",
                        "X-Title" to "Harmonix",
                    ),
                    timeoutMs = 4000,
                )
                val content = data["choices"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                if (!content.isNullOrBlank()) {
                    val out = content.trim().removeSurrounding("\"")
                    cache[cacheKey] = out
                    return out
                }
            }
        }

        // 2. Google Translate Chrome-extension client (translation + romanization).
        runCatching {
            val url = "https://translate.googleapis.com/translate_a/single?client=dict-chrome-ex" +
                "&sl=auto&tl=$baseLang&dt=t&dt=rm&q=${enc(trimmed)}"
            val raw = http.getText(url, timeoutMs = 4000, headers = BROWSER_HEADERS)
            val data = lenient.parseToJsonElement(raw)
            val list = (data as? JsonArray)?.firstOrNull() as? JsonArray
            if (list != null) {
                var romanized: String? = null
                val transBuf = StringBuilder()
                for (seg in list) {
                    val segArr = seg as? JsonArray ?: continue
                    (segArr.getOrNull(0) as? JsonPrimitive)?.contentOrNull?.let { transBuf.append(it) }
                    if (segArr.size > 3) {
                        (segArr.getOrNull(3) as? JsonPrimitive)?.contentOrNull
                            ?.takeIf { it.isNotEmpty() }?.let { romanized = (romanized ?: "") + it }
                    }
                }
                val translatedStr = transBuf.toString().trim()
                val romanizedStr = romanized?.trim()

                // Sing-along mode: prefer the romanized pronunciation for a non-Latin source.
                // Translate mode: fall through to the translated string below.
                if (phonetic && !romanizedStr.isNullOrEmpty()) {
                    cache[cacheKey] = romanizedStr
                    return romanizedStr
                }
                if (translatedStr.isNotEmpty() && translatedStr.lowercase() != trimmed.lowercase()) {
                    cache[cacheKey] = translatedStr
                    return translatedStr
                }
            }
        }

        // 3. Google Input Tools (English romanized → Indic script phonetic). Sing-along only.
        if (phonetic) ITC_MAP[baseLang]?.let { itcCode ->
            runCatching {
                val url = "https://inputtools.google.com/request?text=${enc(trimmed)}&itc=$itcCode&num=1"
                val raw = http.getText(url, timeoutMs = 4000, headers = BROWSER_HEADERS)
                val data = lenient.parseToJsonElement(raw) as? JsonArray
                if (data != null && data.size > 1 &&
                    (data[0] as? JsonPrimitive)?.contentOrNull == "SUCCESS"
                ) {
                    val items = data[1] as? JsonArray
                    if (items != null) {
                        val words = mutableListOf<String>()
                        for (item in items) {
                            val itemArr = item as? JsonArray ?: continue
                            val inner = itemArr.getOrNull(1) as? JsonArray
                            if (inner != null && inner.isNotEmpty()) {
                                (inner[0] as? JsonPrimitive)?.contentOrNull?.let { words.add(it) }
                            } else {
                                (itemArr.getOrNull(0) as? JsonPrimitive)?.contentOrNull?.let { words.add(it) }
                            }
                        }
                        val transliterated = words.joinToString(" ").trim()
                        if (transliterated.isNotEmpty() && transliterated.lowercase() != trimmed.lowercase()) {
                            cache[cacheKey] = transliterated
                            return transliterated
                        }
                    }
                }
            }
        }

        // 4. Android Translate client fallback.
        runCatching {
            val url = "https://translate.googleapis.com/translate_a/single?client=at" +
                "&sl=auto&tl=$baseLang&dt=t&dt=rm&q=${enc(trimmed)}"
            val raw = http.getText(
                url,
                timeoutMs = 4000,
                headers = mapOf("User-Agent" to "AndroidTranslate/5.3.0.RC02.130475354-53000263 5.1 phone TRANSLATE_OPM5_TEST_1"),
            )
            val data = lenient.parseToJsonElement(raw)
            val list = (data as? JsonArray)?.firstOrNull() as? JsonArray
            if (list != null) {
                val buf = StringBuilder()
                for (seg in list) {
                    val segArr = seg as? JsonArray ?: continue
                    (segArr.getOrNull(0) as? JsonPrimitive)?.contentOrNull?.let { buf.append(it) }
                }
                val out = buf.toString().trim()
                if (out.isNotEmpty() && out.lowercase() != trimmed.lowercase()) {
                    cache[cacheKey] = out
                    return out
                }
            }
        }

        // 5. MyMemory translation API.
        runCatching {
            val url = "https://api.mymemory.translated.net/get?q=${enc(trimmed)}&langpair=autodetect|$baseLang"
            val data = http.getJson(url, timeoutMs = 4000)
            val translatedText = data["responseData"]?.jsonObject?.get("translatedText")
                ?.jsonPrimitive?.contentOrNull?.trim()
            if (!translatedText.isNullOrEmpty() &&
                !translatedText.uppercase().contains("MYMEMORY") &&
                !translatedText.uppercase().contains("PLEASE SELECT") &&
                translatedText.lowercase() != trimmed.lowercase()
            ) {
                cache[cacheKey] = translatedText
                return translatedText
            }
        }

        return trimmed
    }

    companion object {
        private val cache = ConcurrentHashMap<String, String>()
        private val lenient = Json { ignoreUnknownKeys = true; isLenient = true }

        private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        private val ITC_MAP = mapOf(
            "te" to "te-t-i0-und", "hi" to "hi-t-i0-und", "ta" to "ta-t-i0-und",
            "kn" to "kn-t-i0-und", "ml" to "ml-t-i0-und", "bn" to "bn-t-i0-und",
            "pa" to "pa-t-i0-und", "gu" to "gu-t-i0-und", "mr" to "mr-t-i0-und",
        )

        val LANG_NAMES = mapOf(
            "en" to "English", "te" to "Telugu", "hi" to "Hindi", "ta" to "Tamil",
            "kn" to "Kannada", "ml" to "Malayalam", "bn" to "Bengali", "pa" to "Punjabi",
            "gu" to "Gujarati", "mr" to "Marathi", "es" to "Spanish", "fr" to "French",
            "de" to "German", "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese",
            "ar" to "Arabic", "pt" to "Portuguese", "it" to "Italian", "ru" to "Russian",
        )

        private val BROWSER_HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
            "Accept" to "*/*",
            "Accept-Language" to "en-US,en;q=0.9",
        )
    }
}
