package com.nandu.harmonix.playback.haptics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class MusicHapticsAnalyzerTest {

    @Test
    fun testSubBassSineTriggersHapticPulse() {
        var pulsesTriggered = 0
        var lastEnergy = 0f
        var lastWasKick = false

        val listener = object : HapticPulseListener {
            override fun onHapticPulse(bassEnergy: Float, isKick: Boolean, leadTimeMs: Long) {
                pulsesTriggered++
                lastEnergy = bassEnergy
                lastWasKick = isKick
            }
        }

        val analyzer = MusicHapticsAnalyzer(listener)
        analyzer.configure(rate = 44100, channelCount = 2)

        // Generate a 50Hz sine wave (strong sub-bass) at high amplitude
        val buffer = FloatArray(4410) // 100ms
        for (i in buffer.indices step 2) {
            val sample = sin(2.0 * PI * 50.0 * (i / 2) / 44100.0).toFloat() * 0.9f
            buffer[i] = sample
            buffer[i + 1] = sample
        }

        analyzer.analyze(buffer, 0, buffer.size)

        assertTrue("Sub-bass 50Hz sine should trigger haptic pulse", pulsesTriggered > 0)
        assertTrue("Sub-bass energy should be significant", lastEnergy > 0.15f)
    }

    @Test
    fun testHighFrequencySineDoesNotTriggerBassPulse() {
        var pulsesTriggered = 0

        val listener = object : HapticPulseListener {
            override fun onHapticPulse(bassEnergy: Float, isKick: Boolean, leadTimeMs: Long) {
                pulsesTriggered++
            }
        }

        val analyzer = MusicHapticsAnalyzer(listener)
        analyzer.configure(rate = 44100, channelCount = 2)

        // Generate a 5000Hz sine wave (treble only)
        val buffer = FloatArray(4410)
        for (i in buffer.indices step 2) {
            val sample = sin(2.0 * PI * 5000.0 * (i / 2) / 44100.0).toFloat() * 0.9f
            buffer[i] = sample
            buffer[i + 1] = sample
        }

        analyzer.analyze(buffer, 0, buffer.size)

        assertEquals("5000Hz treble should be attenuated below haptic threshold", 0, pulsesTriggered)
    }

    @Test
    fun testDisablePreventsPulses() {
        var pulsesTriggered = 0
        val analyzer = MusicHapticsAnalyzer(object : HapticPulseListener {
            override fun onHapticPulse(bassEnergy: Float, isKick: Boolean, leadTimeMs: Long) {
                pulsesTriggered++
            }
        })
        analyzer.configure(44100, 2)
        analyzer.isEnabled = false

        val buffer = FloatArray(4410) { 1.0f }
        analyzer.analyze(buffer, 0, buffer.size)

        assertEquals(0, pulsesTriggered)
    }
}
