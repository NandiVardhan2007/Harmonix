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
    val BASE_URL get() = com.nandu.harmonix.data.security.StringShield.NVIDIA_NIM_API_URL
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
        val cacheKey = "ph_$baseLang::$trimmed".lowercase()
        cache[cacheKey]?.let { return it }

        val scriptLabel = NATIVE_SCRIPT_NAMES[baseLang] ?: LANG_NAMES[baseLang] ?: baseLang

        // 1. LLM phonetic sing-along transliteration (when API key is configured).
        if (apiKey.isNotEmpty()) {
            runCatching {
                val prompt = """
                    You are an expert song lyric sing-along phonetic transliterator for Harmonix Music.
                    Transliterate the following song lyrics line phonetically into $scriptLabel so that a listener can sing along with the EXACT native pronunciation.
                    - Target language/script: $scriptLabel
                    - IMPORTANT: Write the lyrics in the characters/script of $scriptLabel. Do NOT translate the meaning. Only provide the phonetic sound written in $scriptLabel characters.
                    - Example: If the original lyrics are "I love you" and target is Telugu, output "ఐ లవ్ యు".
                    - Output ONLY the single transliterated line in $scriptLabel, with no extra notes, quotes, or markdown.
                """.trimIndent()

                val body = buildJsonObject {
                    put("model", model)
                    put("messages", JsonArray(listOf(
                        buildJsonObject { put("role", "system"); put("content", prompt) },
                        buildJsonObject { put("role", "user"); put("content", trimmed) },
                    )))
                    put("temperature", 0.1)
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
                    timeoutMs = 5000,
                )
                val content = data["choices"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                if (!content.isNullOrBlank() && !content.equals("null", ignoreCase = true)) {
                    val out = content.trim().removeSurrounding("\"")
                    cache[cacheKey] = out
                    return out
                }
            }
        }

        // 2. Google Translate Chrome-extension client (translation + romanization).
        var romanizedStr: String? = null
        var translatedStr: String? = null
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
                translatedStr = transBuf.toString().trim().takeIf { it.isNotEmpty() }
                romanizedStr = romanized?.trim()?.takeIf { it.isNotEmpty() }
            }
        }

        // 3. For English target: Sing-along is in Latin/English romanized alphabet.
        if (baseLang == "en") {
            val out = romanizedStr ?: translatedStr
            if (!out.isNullOrBlank()) {
                cache[cacheKey] = out
                return out
            }
        }

        // 4. For Indic languages (Telugu, Hindi, Tamil, Kannada, Malayalam, Bengali, Punjabi, Gujarati, Marathi):
        // Use Google Input Tools with the phonetic Latin sound to generate native script.
        ITC_MAP[baseLang]?.let { itcCode ->
            runCatching {
                val phoneticLatin = romanizedStr ?: trimmed
                val url = "https://inputtools.google.com/request?text=${enc(phoneticLatin)}&itc=$itcCode&num=1"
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

        // 5. Fallback: If translated string exists in target script, use it.
        if (!translatedStr.isNullOrEmpty() && translatedStr.lowercase() != trimmed.lowercase()) {
            cache[cacheKey] = translatedStr
            return translatedStr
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

        val NATIVE_SCRIPT_NAMES = mapOf(
            "te" to "Telugu script (తెలుగు)",
            "hi" to "Hindi Devanagari script (हिन्दी)",
            "en" to "English Latin alphabet",
            "ta" to "Tamil script (தமிழ்)",
            "kn" to "Kannada script (ಕನ್ನಡ)",
            "ml" to "Malayalam script (മലയാളം)",
            "bn" to "Bengali script (বাংলা)",
            "mr" to "Marathi Devanagari script (मराठी)",
            "gu" to "Gujarati script (ગુજરાતી)",
            "pa" to "Punjabi Gurmukhi script (ਪੰਜਾਬੀ)",
            "es" to "Spanish (Español)",
            "fr" to "French (Français)",
            "de" to "German (Deutsch)",
            "ja" to "Japanese Kana / Romaji (日本語)",
            "ko" to "Korean Hangul (한국어)",
            "zh" to "Chinese Pinyin / Hanzi (中文)",
            "ar" to "Arabic script (العربية)",
            "pt" to "Portuguese (Português)",
            "it" to "Italian (Italiano)",
            "ru" to "Russian Cyrillic script (Русский)",
        )

        private val BROWSER_HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
            "Accept" to "*/*",
            "Accept-Language" to "en-US,en;q=0.9",
        )
    }
}
