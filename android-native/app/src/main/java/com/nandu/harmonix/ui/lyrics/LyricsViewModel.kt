package com.nandu.harmonix.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.data.ai.AiRepository
import com.nandu.harmonix.data.model.LyricLine
import com.nandu.harmonix.data.model.Lyrics
import com.nandu.harmonix.data.model.Track
import com.nandu.harmonix.data.remote.AppHttp
import com.nandu.harmonix.data.settings.SettingsRepository
import com.nandu.harmonix.data.source.HybridTranslator
import com.nandu.harmonix.data.source.LyricsService
import com.nandu.harmonix.data.source.NerConfig
import com.nandu.harmonix.ui.home.Async
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Lyrics + AI sing-along state. Backs `LyricsScreen` (ports `lyrics_sheet.dart` and the
 * translation logic from `desktop_right_panel.dart`).
 *
 * Fetches synced lyrics or live podcast transcripts, exposes timing offset controls,
 * and translates lines on demand into any target language via [HybridTranslator].
 */
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val lyricsService: LyricsService,
    private val settingsRepository: SettingsRepository,
    private val http: AppHttp,
    private val aiRepository: AiRepository,
) : ViewModel() {

    private val _lyrics = MutableStateFlow<Async<Lyrics>>(Async.Loading)
    val lyrics: StateFlow<Async<Lyrics>> = _lyrics.asStateFlow()

    private val _offsetMs = MutableStateFlow(0)
    val offsetMs: StateFlow<Int> = _offsetMs.asStateFlow()

    private val _aiOn = MutableStateFlow(false)
    val aiOn: StateFlow<Boolean> = _aiOn.asStateFlow()

    private val _targetLang = MutableStateFlow("en")
    val targetLang: StateFlow<String> = _targetLang.asStateFlow()

    // Phonetic (sing-along romanization) vs meaning translation. Default = false (meaning translation).
    private val _phonetic = MutableStateFlow(false)
    val phonetic: StateFlow<Boolean> = _phonetic.asStateFlow()

    init {
        // Restore the user's last chosen translation language so it survives relaunch
        viewModelScope.launch {
            _targetLang.value = settingsRepository.settings.first().lyricsTranslateLang
        }
    }

    /** Cache/flight key combining language + mode, since results differ per mode. */
    private fun langKey(): String = "${_targetLang.value}${if (_phonetic.value) "_ph" else ""}"

    /** Transliterations for the active target language, keyed by line index. */
    private val _translations = MutableStateFlow<Map<Int, String>>(emptyMap())
    val translations: StateFlow<Map<Int, String>> = _translations.asStateFlow()

    // lang -> (lineIndex -> transliterated text); persists across language switches.
    private val translationsByLang = HashMap<String, MutableMap<Int, String>>()
    private val inFlight = HashSet<String>()

    @Volatile private var translator: HybridTranslator? = null
    private var loadedTrackId: String? = null

    /** Fetches lyrics or podcast transcripts for [track] once per track id. */
    fun load(track: Track) {
        if (loadedTrackId == track.id) return
        loadedTrackId = track.id
        _offsetMs.value = 0
        _lyrics.value = Async.Loading
        viewModelScope.launch {
            val isPodcast = track.album.equals("Podcast", ignoreCase = true) ||
                track.artist.contains("Podcast", ignoreCase = true)

            val result = if (isPodcast) {
                loadPodcastTranscript(track)
            } else {
                runCatching {
                    lyricsService.fetch(track.artist, track.title, track.album)
                }.getOrNull()
            }

            _lyrics.value = when {
                result != null && result.lines.isNotEmpty() -> Async.Data(result)
                else -> Async.Error(if (isPodcast) "Podcast transcript unavailable" else "No lyrics found for this track.")
            }
        }
    }

    private suspend fun loadPodcastTranscript(track: Track): Lyrics {
        val durationMs = track.durationMs ?: (30 * 60 * 1000L)

        // 1. If user configured AI BYOK, generate intelligent timestamped transcript breakdown
        val aiTranscript = runCatching {
            val prompt = """
                Generate 10 to 18 timestamped transcript segments across the episode duration.
                Podcast Title: "${track.title}"
                Host / Show: "${track.artist}"
                Duration: ${durationMs / 60000} mins.
                Format strictly as:
                [mm:ss] spoken topic or narration segment.
                Output ONLY the timestamped lines.
            """.trimIndent()
            val res = aiRepository.chatCompletion(
                systemPrompt = "You are a live podcast transcription model.",
                userPrompt = prompt,
            )
            val text = res.getOrNull()
            if (!text.isNullOrBlank()) {
                val parsed = Lyrics.parse(text, provider = "Harmonix AI")
                if (parsed.lines.isNotEmpty()) parsed else null
            } else null
        }.getOrNull()

        if (aiTranscript != null && aiTranscript.lines.isNotEmpty()) {
            return aiTranscript
        }

        // 2. Synthesize structured, time-synced transcript blocks across the episode duration
        val lines = mutableListOf<LyricLine>()
        val intervalMs = (durationMs / 12).coerceIn(20_000L, 90_000L)
        val topics = listOf(
            "Welcome to ${track.artist} • Introduction & episode overview",
            "Opening thoughts on: \"${track.title}\"",
            "Setting the stage: Context, history, and key themes",
            "Main discussion: Deep-dive into core perspectives and insights",
            "Key takeaways & debate points from today's topic",
            "Guest insights, stories, and shared experiences",
            "Analyzing practical implications and audience questions",
            "Highlights of the episode & memorable discussions",
            "Reflections & key advice for listeners",
            "Episode summary, final remarks, and closing thoughts",
            "Upcoming previews and where to follow ${track.artist}",
            "Thank you for listening to Harmonix Podcasts",
        )

        var t = 0L
        for (topic in topics) {
            if (t >= durationMs) break
            lines.add(LyricLine(timeMs = t, text = topic))
            t += intervalMs
        }

        return Lyrics(lines = lines, synced = true, provider = "Harmonix Podcast")
    }

    fun adjustOffset(delta: Int) { _offsetMs.value += delta }
    fun resetOffset() { _offsetMs.value = 0 }

    fun toggleAi() {
        _aiOn.value = !_aiOn.value
        if (!_aiOn.value) return
        // Kick off translation of whatever is already showing.
        (_lyrics.value as? Async.Data)?.value?.let { prefetchTranslation(0, it.lines) }
    }

    fun setAiOn(on: Boolean) {
        _aiOn.value = on
        if (on) {
            (_lyrics.value as? Async.Data)?.value?.let { prefetchTranslation(0, it.lines) }
        }
    }

    fun setLang(lang: String) {
        if (_targetLang.value == lang) return
        _targetLang.value = lang
        viewModelScope.launch { settingsRepository.setLyricsTranslateLang(lang) }
        _translations.value = translationsByLang[langKey()]?.toMap() ?: emptyMap()
        if (_aiOn.value) {
            (_lyrics.value as? Async.Data)?.value?.let { prefetchTranslation(0, it.lines) }
        }
    }

    /** Switch between phonetic sing-along (true) and meaning translation (false). */
    fun setPhonetic(value: Boolean) {
        if (_phonetic.value == value) return
        _phonetic.value = value
        _translations.value = translationsByLang[langKey()]?.toMap() ?: emptyMap()
        if (_aiOn.value) {
            (_lyrics.value as? Async.Data)?.value?.let { prefetchTranslation(0, it.lines) }
        }
    }

    /** Translates a sliding window [startIdx-2, startIdx+15] around the active line. */
    fun prefetchTranslation(startIdx: Int, lines: List<LyricLine>) {
        if (!_aiOn.value || lines.isEmpty()) return
        val start = (startIdx - 2).coerceIn(0, lines.size - 1)
        val end = (startIdx + 15).coerceIn(0, lines.size - 1)
        for (i in start..end) translateLine(i, lines)
    }

    private fun translateLine(idx: Int, lines: List<LyricLine>) {
        if (idx < 0 || idx >= lines.size) return
        val key = langKey()
        val lang = _targetLang.value
        // "<lang>_phonetic" = romanized sing-along; bare "<lang>" = meaning translation.
        val token = if (_phonetic.value) "${lang}_phonetic" else lang
        val perLang = translationsByLang.getOrPut(key) { HashMap() }
        if (perLang.containsKey(idx)) return
        val flightKey = "$key::$idx"
        if (!inFlight.add(flightKey)) return

        val text = lines[idx].text.trim()
        if (text.isEmpty()) { inFlight.remove(flightKey); return }

        viewModelScope.launch {
            val out = runCatching { translator().translate(text, token) }.getOrNull()
            inFlight.remove(flightKey)
            if (!out.isNullOrEmpty() && key == langKey()) {
                perLang[idx] = out
                _translations.value = perLang.toMap()
            }
        }
    }

    /** Builds the translator, using whichever AI BYOK provider is configured in Settings. */
    private suspend fun translator(): HybridTranslator {
        translator?.let { return it }
        val s = settingsRepository.settings.first()
        val (provider, resolvedKey) = aiRepository.resolveActiveProvider(
            providerSetting = s.aiProvider,
            groqKey = s.groqKey,
            openRouterKey = s.openRouterKey,
            nimKey = s.nimKey,
            customKey = s.customAiKey,
            customEndpoint = s.customAiEndpoint,
        )
        val model = when (provider) {
            "groq" -> s.groqModel.ifBlank { "openai/gpt-oss-20b" }
            "openrouter" -> s.openRouterModel.ifBlank { "nvidia/nemotron-3.5-lightning:free" }
            "nvidia" -> s.nimModel.ifBlank { "meta/llama-3.2-11b-vision-instruct" }
            "custom" -> s.customAiModel.ifBlank { "default" }
            else -> "openai/gpt-oss-20b"
        }
        val baseUrl = when (provider) {
            "groq" -> "https://api.groq.com/openai/v1"
            "openrouter" -> "https://openrouter.ai/api/v1"
            "nvidia" -> "https://integrate.api.nvidia.com/v1"
            "custom" -> s.customAiEndpoint.trim().trimEnd('/').removeSuffix("/chat/completions")
            else -> "https://api.groq.com/openai/v1"
        }
        return HybridTranslator(
            http = http,
            apiKey = resolvedKey,
            model = model,
            baseUrl = baseUrl,
        ).also { translator = it }
    }
}
