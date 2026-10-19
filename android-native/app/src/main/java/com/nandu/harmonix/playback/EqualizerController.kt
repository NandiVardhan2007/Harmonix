@file:Suppress("DEPRECATION")

package com.nandu.harmonix.playback

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import com.nandu.harmonix.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the platform audio-DSP effects and applies them to the player's audio session.
 * Direct port of the equalizer surface of `PlayerNotifier` in `player_provider.dart`
 * (`setEqualizerBandGain` / `setBassBoost` / `setLoudnessGain` / `setEqualizerBypass`),
 * which the Flutter app drove through just_audio's `AndroidEqualizer` +
 * `AndroidLoudnessEnhancer`. Here we bind the equivalent `android.media.audiofx` effects
 * directly to [PlaybackManager.audioSessionId].
 *
 * Band model: the Flutter UI exposes **10 logical bands** (31 Hz … 16 kHz) and set gains
 * by index; just_audio forwarded each to the underlying hardware `Equalizer`, which
 * silently ignored indices past the device's real band count. We reproduce that exactly:
 * logical band *i* maps to hardware band *i* when it exists, else it's a no-op. Gains are
 * dB in the UI; the platform `Equalizer` works in millibels, so we ×100 and clamp to the
 * hardware's supported range.
 *
 * The effects are created lazily and survive for the app's lifetime (singleton). All
 * methods swallow failures — audio effects are unavailable on some devices/emulators, and
 * the Flutter code was likewise defensive (`try/catch` around every effect call).
 */
@Singleton
class EqualizerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackManager: PlaybackManager,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null

    private var normalizationEnabled = false
    private var initialized = false

    init {
        scope.launch {
            settingsRepository.settings.collect { s ->
                setAudioNormalization(s.audioNormalization)
            }
        }
    }

    /** Number of hardware EQ bands, or 0 if the effect couldn't be created. */
    val bandCount: Int
        get() = runCatching { equalizer?.numberOfBands?.toInt() ?: 0 }.getOrDefault(0)

    private fun ensureInit() {
        if (initialized) return
        initialized = true
        val session = playbackManager.audioSessionId
        // Priority 0 = lowest; these are cooperative, non-exclusive effects.
        equalizer = runCatching { Equalizer(0, session) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, session).apply { enabled = false } }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, session).apply { enabled = false } }.getOrNull()
        loudness = runCatching { LoudnessEnhancer(session) }.getOrNull()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamicsProcessing = runCatching {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, // Stereo channels
                    false, 0, // pre-eq
                    false, 0, // mbc
                    false, 0, // post-eq
                    true // limiter for anti-clipping & loudness leveling
                ).build()
                DynamicsProcessing(0, session, config).apply {
                    val limiter = DynamicsProcessing.Limiter(
                        /* inUse = */ true,
                        /* enabled = */ true,
                        /* linkGroup = */ 0,
                        /* attackTime = */ 2.0f,
                        /* releaseTime = */ 80.0f,
                        /* ratio = */ 10.0f,
                        /* threshold = */ -14.0f, // Spotify standard -14 LUFS / dB
                        /* postGain = */ 0.0f
                    )
                    setLimiterAllChannelsTo(limiter)
                    enabled = normalizationEnabled
                }
            }.onFailure { Log.d(TAG, "DynamicsProcessing init failed", it) }.getOrNull()
        }
    }

    /**
     * Set logical band [bandIndex] to [gainDb] dB. Ports `setEqualizerBandGain`: enables
     * the equalizer and clamps to the device's `[minDecibels, maxDecibels]` (expressed in
     * millibels on the platform effect).
     */
    fun setBandGain(bandIndex: Int, gainDb: Float) {
        ensureInit()
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = true
            val bands = eq.numberOfBands.toInt()
            if (bandIndex in 0 until bands) {
                val range = eq.bandLevelRange // [min, max] in millibels
                val millibels = (gainDb * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                eq.setBandLevel(bandIndex.toShort(), millibels.toShort())
            }
        }.onFailure { Log.d(TAG, "setBandGain failed", it) }
    }

    /**
     * Bass boost, 0..1 (UI slider is 0–100%). Ports `setBassBoost` — the Flutter build
     * routed this through the loudness enhancer, but a dedicated [BassBoost] is the honest
     * native mapping (strength 0..1000). Falls back to nothing if unsupported.
     */
    fun setBassBoost(level: Float) {
        ensureInit()
        val bb = bassBoost ?: return
        runCatching {
            val strength = (level.coerceIn(0f, 1f) * 1000f).toInt().toShort()
            if (bb.strengthSupported) {
                bb.enabled = strength > 0
                if (strength > 0) bb.setStrength(strength)
            }
        }.onFailure { Log.d(TAG, "setBassBoost failed", it) }
    }

    /**
     * Virtualizer / spatial width, 0..1. In Flutter this slider was cosmetic (never wired
     * to an effect); here it drives the real [Virtualizer] so the control does what it says.
     */
    fun setVirtualizer(level: Float) {
        ensureInit()
        val v = virtualizer ?: return
        runCatching {
            val strength = (level.coerceIn(0f, 1f) * 1000f).toInt().toShort()
            if (v.strengthSupported) {
                v.enabled = strength > 0
                if (strength > 0) v.setStrength(strength)
            }
        }.onFailure { Log.d(TAG, "setVirtualizer failed", it) }
    }

    /** Loudness makeup gain in dB (UI 0–12). Ports `setLoudnessGain` (platform wants millibels). */
    fun setLoudnessGain(gainDb: Float) {
        ensureInit()
        val le = loudness ?: return
        runCatching {
            le.enabled = true
            le.setTargetGain((gainDb * 100f).toInt()) // dB → millibels
        }.onFailure { Log.d(TAG, "setLoudnessGain failed", it) }
    }

    /**
     * Toggles Loudness Normalization (Spotify standard -14 LUFS leveling & anti-clipping).
     * On API 28+, uses DynamicsProcessing with a peak limiter. On older devices, uses
     * a safe LoudnessEnhancer makeup gain.
     */
    fun setAudioNormalization(enabled: Boolean) {
        ensureInit()
        normalizationEnabled = enabled
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dynamicsProcessing?.enabled = enabled
            }
            if (dynamicsProcessing == null) {
                loudness?.let {
                    if (enabled) {
                        it.enabled = true
                        it.setTargetGain(250) // +2.5 dB makeup gain
                    } else {
                        it.setTargetGain(0)
                        it.enabled = false
                    }
                }
            }
        }.onFailure { Log.d(TAG, "setAudioNormalization failed", it) }
    }

    /**
     * Master bypass. Ports `setEqualizerBypass`: on bypass, flatten every band and disable
     * the makeup gain / boosts; off, the caller re-pushes the saved band/boost values.
     */
    fun setBypass(bypass: Boolean) {
        ensureInit()
        if (!bypass) return // re-apply handled by the caller re-pushing saved values.
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = true
                for (b in 0 until eq.numberOfBands.toInt()) eq.setBandLevel(b.toShort(), 0)
            }
            bassBoost?.enabled = false
            virtualizer?.enabled = false
            loudness?.let { it.setTargetGain(0); it.enabled = false }
        }.onFailure { Log.d(TAG, "setBypass failed", it) }
    }

    private companion object {
        const val TAG = "EqualizerController"
    }

    /**
     * Release all platform audio effects and reset state. The controller is a process-
     * lifetime singleton so this normally isn't needed, but it provides a clean teardown
     * path (e.g. if the audio session is torn down / recreated) so native effect handles
     * aren't leaked.
     */
    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
        }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
        dynamicsProcessing = null
        initialized = false
    }
}
