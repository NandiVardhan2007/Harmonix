package com.nandu.harmonix.ui.equalizer

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nandu.harmonix.playback.EqualizerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject

/**
 * State + persistence for the equalizer screen. Direct port of `equalizer_screen.dart`'s
 * `State` (bands map, presets, bassBoost/virtualizer/loudnessGain, master DSP toggle) and
 * its SharedPreferences round-trip. Effects are pushed to [EqualizerController], which owns
 * the platform AudioEffects.
 *
 * The 10 band labels and 8 presets are copied verbatim from the Flutter screen so the
 * sound is identical. Persistence uses a dedicated prefs file (the Flutter build stored EQ
 * separately from the main settings too).
 */
@HiltViewModel
class EqualizerViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val controller: EqualizerController,
) : ViewModel() {

    private val prefs = context.getSharedPreferences("harmonix_equalizer", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    init {
        load()
        // Push the restored profile to the DSP on first construction (if DSP is active).
        if (_state.value.dspActive) applyAllToDsp()
    }

    // ---- Mutations (port the Flutter handlers) --------------------------------------

    fun applyPreset(name: String) {
        val preset = PRESETS[name] ?: return
        val (bass, virt, loud) = presetExtras(name)
        _state.value = _state.value.copy(
            selectedPreset = name,
            bands = BAND_LABELS.map { preset[it] ?: 0f },
            bassBoost = bass,
            virtualizer = virt,
            loudnessGain = loud,
        )
        if (_state.value.dspActive) applyAllToDsp()
        save()
    }

    fun setBand(index: Int, gainDb: Float) {
        if (index !in BAND_LABELS.indices) return
        val bands = _state.value.bands.toMutableList().also { it[index] = gainDb }
        _state.value = _state.value.copy(bands = bands, selectedPreset = "Custom")
        if (_state.value.dspActive) controller.setBandGain(index, gainDb)
        save()
    }

    fun setBassBoost(level: Float) {
        _state.value = _state.value.copy(bassBoost = level, selectedPreset = "Custom")
        if (_state.value.dspActive) controller.setBassBoost(level)
        save()
    }

    fun setVirtualizer(level: Float) {
        _state.value = _state.value.copy(virtualizer = level, selectedPreset = "Custom")
        if (_state.value.dspActive) controller.setVirtualizer(level)
        save()
    }

    fun setLoudnessGain(gainDb: Float) {
        _state.value = _state.value.copy(loudnessGain = gainDb, selectedPreset = "Custom")
        if (_state.value.dspActive) controller.setLoudnessGain(gainDb)
        save()
    }

    /** Master DSP switch. Ports `_toggleDsp`: off → flatten everything, on → re-apply. */
    fun setDspActive(active: Boolean) {
        _state.value = _state.value.copy(dspActive = active)
        if (active) applyAllToDsp() else controller.setBypass(true)
        save()
    }

    // ---- DSP push -------------------------------------------------------------------

    private fun applyAllToDsp() {
        val s = _state.value
        s.bands.forEachIndexed { i, g -> controller.setBandGain(i, g) }
        controller.setBassBoost(s.bassBoost)
        controller.setVirtualizer(s.virtualizer)
        controller.setLoudnessGain(s.loudnessGain)
    }

    // ---- Persistence (JSON in SharedPreferences) ------------------------------------

    private fun save() {
        val s = _state.value
        val obj = JSONObject().apply {
            put("preset", s.selectedPreset)
            put("bands", JSONObject().apply {
                BAND_LABELS.forEachIndexed { i, label -> put(label, s.bands[i].toDouble()) }
            })
            put("bassBoost", s.bassBoost.toDouble())
            put("virtualizer", s.virtualizer.toDouble())
            put("loudnessGain", s.loudnessGain.toDouble())
            put("dspActive", s.dspActive)
        }
        viewModelScope.launch {
            runCatching { prefs.edit().putString(KEY, obj.toString()).apply() }
        }
    }

    private fun load() {
        runCatching {
            val raw = prefs.getString(KEY, null) ?: return
            val obj = JSONObject(raw)
            val bandsObj = obj.optJSONObject("bands")
            val bands = BAND_LABELS.map { label ->
                bandsObj?.optDouble(label, 0.0)?.toFloat() ?: 0f
            }
            _state.value = EqualizerState(
                selectedPreset = obj.optString("preset", "Flat"),
                bands = bands,
                bassBoost = obj.optDouble("bassBoost", 0.0).toFloat(),
                virtualizer = obj.optDouble("virtualizer", 0.0).toFloat(),
                loudnessGain = obj.optDouble("loudnessGain", 0.0).toFloat(),
                dspActive = obj.optBoolean("dspActive", true),
            )
        }
    }

    /** Export the current profile as a shareable JSON string (ports the export button). */
    fun exportProfile(): String = prefs.getString(KEY, "{}") ?: "{}"

    /** Import a profile JSON string (ports the paste-import flow). */
    fun importProfile(jsonStr: String) {
        runCatching {
            val obj = JSONObject(jsonStr)
            val bandsObj = obj.optJSONObject("bands")
            val bands = BAND_LABELS.mapIndexed { i, label ->
                bandsObj?.optDouble(label, _state.value.bands[i].toDouble())?.toFloat()
                    ?: _state.value.bands[i]
            }
            _state.value = _state.value.copy(
                selectedPreset = "Imported Custom",
                bands = bands,
                bassBoost = obj.optDouble("bassBoost", _state.value.bassBoost.toDouble()).toFloat(),
                virtualizer = obj.optDouble("virtualizer", _state.value.virtualizer.toDouble()).toFloat(),
                loudnessGain = obj.optDouble("loudnessGain", _state.value.loudnessGain.toDouble()).toFloat(),
            )
            if (_state.value.dspActive) applyAllToDsp()
            save()
        }
    }

    companion object {
        private const val KEY = "eq_profile_v1"

        /** 10 logical bands, verbatim from `equalizer_screen.dart`. */
        val BAND_LABELS = listOf(
            "31 Hz", "63 Hz", "125 Hz", "250 Hz", "500 Hz",
            "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz",
        )

        /** Preset gain tables, verbatim from `equalizer_screen.dart`. */
        val PRESETS: Map<String, Map<String, Float>> = linkedMapOf(
            "Flat" to bandMap(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "South Indian Mass Bass" to bandMap(9f, 8f, 6f, 3f, 1f, 0f, 2f, 4f, 5f, 3f),
            "Bass Boost" to bandMap(8f, 7f, 5f, 2f, 0f, 0f, 0f, 1f, 2f, 1f),
            "Vocal Clarity" to bandMap(-2f, -1f, 1f, 3f, 6f, 7f, 6f, 4f, 2f, 1f),
            "Electronic Dance" to bandMap(7f, 6f, 4f, 1f, -1f, 1f, 3f, 5f, 6f, 5f),
            "Rock" to bandMap(5f, 4f, 3f, 1f, -2f, 1f, 3f, 5f, 5f, 4f),
            "Pop" to bandMap(2f, 3f, 4f, 2f, 4f, 5f, 4f, 3f, 2f, 1f),
            "Acoustic Melody" to bandMap(2f, 3f, 3f, 2f, 4f, 4f, 3f, 3f, 4f, 3f),
        )

        private fun bandMap(vararg gains: Float): Map<String, Float> =
            BAND_LABELS.mapIndexed { i, label -> label to gains[i] }.toMap()

        /** Per-preset bass/virtualizer/loudness, ports the `if (name == ...)` block. */
        fun presetExtras(name: String): Triple<Float, Float, Float> = when (name) {
            "South Indian Mass Bass" -> Triple(0.85f, 0f, 4f)
            "Bass Boost" -> Triple(0.75f, 0f, 2f)
            "Electronic Dance" -> Triple(0.5f, 0.4f, 1.5f)
            else -> Triple(0f, 0f, 0f)
        }
    }
}

/** UI state for the equalizer screen. */
data class EqualizerState(
    val selectedPreset: String = "Flat",
    val bands: List<Float> = List(10) { 0f },  // dB per band, index-aligned with BAND_LABELS
    val bassBoost: Float = 0f,      // 0..1
    val virtualizer: Float = 0f,    // 0..1
    val loudnessGain: Float = 0f,   // 0..12 dB
    val dspActive: Boolean = true,
)
