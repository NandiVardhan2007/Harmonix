package com.nandu.harmonix.playback.haptics

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

interface HapticPulseListener {
    fun onHapticPulse(
        bassEnergy: Float,
        isKick: Boolean,
        leadTimeMs: Long,
    )
}

/**
 * Real-time PCM analyzer fed straight from decoded audio buffers.
 * Runs a 100Hz biquad low-pass filter to isolate kicks and sub-bass transients
 * for synchronized tactile haptic vibration.
 */
class MusicHapticsAnalyzer(
    private val pulseListener: HapticPulseListener,
) {
    @Volatile
    var isEnabled: Boolean = true

    private var sampleRate: Int = 44100
    private var channels: Int = 2

    // Biquad 100Hz Low-Pass coefficients
    private var lpB0 = 1f; private var lpB1 = 0f; private var lpB2 = 0f
    private var lpA1 = 0f; private var lpA2 = 0f
    private var lpX1 = 0f; private var lpX2 = 0f
    private var lpY1 = 0f; private var lpY2 = 0f

    private var previousBassEnergy = 0f

    fun configure(rate: Int, channelCount: Int) {
        if (rate <= 0) return
        sampleRate = rate
        channels = channelCount

        val cutoffHz = 100.0
        val q = 0.7071
        val w0 = 2.0 * PI * cutoffHz / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        val cosw0 = cos(w0)

        val a0 = 1.0 + alpha
        lpB0 = (((1.0 - cosw0) * 0.5) / a0).toFloat()
        lpB1 = ((1.0 - cosw0) / a0).toFloat()
        lpB2 = (((1.0 - cosw0) * 0.5) / a0).toFloat()
        lpA1 = ((-2.0 * cosw0) / a0).toFloat()
        lpA2 = ((1.0 - alpha) / a0).toFloat()

        lpX1 = 0f; lpX2 = 0f; lpY1 = 0f; lpY2 = 0f
    }

    /**
     * Analyzes decoded float PCM buffer in-place on the audio callback thread.
     */
    fun analyze(buffer: FloatArray, offset: Int, length: Int, leadTimeMs: Long = 20L) {
        if (!isEnabled || length <= 0) return

        var sumSq = 0f
        val step = maxOf(1, channels)

        for (i in offset until (offset + length) step step) {
            val sample = buffer[i]
            // Biquad 100Hz filter tick
            val filtered = lpB0 * sample + lpB1 * lpX1 + lpB2 * lpX2 - lpA1 * lpY1 - lpA2 * lpY2
            lpX2 = lpX1
            lpX1 = sample
            lpY2 = lpY1
            lpY1 = filtered

            sumSq += filtered * filtered
        }

        val frameCount = length / step
        val bassRms = if (frameCount > 0) sqrt(sumSq / frameCount) else 0f

        // Kick detection: transient spike above threshold and previous energy
        val isKick = bassRms > 0.18f && bassRms > (previousBassEnergy * 1.45f)
        previousBassEnergy = bassRms

        if (isKick || bassRms > 0.22f) {
            pulseListener.onHapticPulse(bassRms, isKick, leadTimeMs)
        }
    }
}
