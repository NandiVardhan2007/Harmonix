package com.nandu.harmonix.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
 * Fetches synced lyrics for the current track, exposes a user-adjustable sync offset,
 * and — when AI sing-along is toggled on — transliterates lines on demand in a sliding
 * window around the active line via [HybridTranslator].
 */
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val lyricsService: LyricsService,
    private val settingsRepository: SettingsRepository,
    private val http: AppHttp,
) : ViewModel() {

    private val _lyrics = MutableStateFlow<Async<Lyrics>>(Async.Loading)
    val lyrics: StateFlow<Async<Lyrics>> = _lyrics.asStateFlow()

    private val _offsetMs = MutableStateFlow(0)
    val offsetMs: StateFlow<Int> = _offsetMs.asStateFlow()

    private val _aiOn = MutableStateFlow(false)
    val aiOn: StateFlow<Boolean> = _aiOn.asStateFlow()

    private val _targetLang = MutableStateFlow("en")
    val targetLang: StateFlow<String> = _targetLang.asStateFlow()

    init {
        // Restore the user's last chosen translation language so it survives relaunch
        // instead of resetting to English every time.
        viewModelScope.launch {
            _targetLang.value = settingsRepository.settings.first().lyricsTranslateLang
        }
    }

    /** Transliterations for the active target language, keyed by line index. */
    private val _translations = MutableStateFlow<Map<Int, String>>(emptyMap())
    val translations: StateFlow<Map<Int, String>> = _translations.asStateFlow()

    // lang -> (lineIndex -> transliterated text); persists across language switches.
    private val translationsByLang = HashMap<String, MutableMap<Int, String>>()
    private val inFlight = HashSet<String>()

    @Volatile private var translator: HybridTranslator? = null
    private var loadedTrackId: String? = null

    /** Fetches lyrics for [track] once per track id (called from the screen on track change). */
    fun load(track: Track) {
        if (loadedTrackId == track.id) return
        loadedTrackId = track.id
        _offsetMs.value = 0
        _lyrics.value = Async.Loading
        viewModelScope.launch {
            val result = runCatching {
                lyricsService.fetch(track.artist, track.title, track.album)
            }.getOrNull()
            _lyrics.value = when {
                result != null && result.lines.isNotEmpty() -> Async.Data(result)
                else -> Async.Error("No lyrics found for this track.")
            }
        }
    }

    fun adjustOffset(delta: Int) { _offsetMs.value += delta }
    fun resetOffset() { _offsetMs.value = 0 }

    fun toggleAi() {
        _aiOn.value = !_aiOn.value
        if (!_aiOn.value) return
        // Kick off translation of whatever is already showing.
        (_lyrics.value as? Async.Data)?.value?.let { prefetchTranslation(0, it.lines) }
    }

    fun setLang(lang: String) {
        if (_targetLang.value == lang) return
        _targetLang.value = lang
        viewModelScope.launch { settingsRepository.setLyricsTranslateLang(lang) }
        _translations.value = translationsByLang[lang]?.toMap() ?: emptyMap()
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
        val lang = _targetLang.value
        val perLang = translationsByLang.getOrPut(lang) { HashMap() }
        if (perLang.containsKey(idx)) return
        val flightKey = "$lang::$idx"
        if (!inFlight.add(flightKey)) return

        val text = lines[idx].text.trim()
        if (text.isEmpty()) { inFlight.remove(flightKey); return }

        viewModelScope.launch {
            val out = runCatching { translator().translate(text, lang) }.getOrNull()
            inFlight.remove(flightKey)
            if (!out.isNullOrEmpty() && lang == _targetLang.value) {
                perLang[idx] = out
                _translations.value = perLang.toMap()
            }
        }
    }

    /** Builds the translator once, reading the current NIM key/model from settings. */
    private suspend fun translator(): HybridTranslator {
        translator?.let { return it }
        val s = settingsRepository.settings.first()
        val key = s.nimKey.ifEmpty { NerConfig.BUILD_API_KEY }
        val model = s.nimModel.ifEmpty { NerConfig.DEFAULT_MODEL }
        return HybridTranslator(http, key, model).also { translator = it }
    }
}
