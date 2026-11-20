package com.nandu.harmonix.playback

/**
 * Verified Harmonix Audiophile Signal Path models.
 * Tracks source streaming, hardware decryption, C++20 DSP NDK processing,
 * and Android AudioTrack HAL routing.
 */

data class PathCheck(
    val label: String,
    val detail: String,
    val passed: Boolean,
)

data class SignalPathReport(
    val checks: List<PathCheck>,
    val bitPerfect: Boolean,
    val directToHal: Boolean,
    val sourceLabel: String,
    val sourceRateHz: Int = 44100,
    val sourceBitDepth: Int = 16,
    val appRateHz: Int = 44100,
    val outputRateHz: Int = 44100,
    val dspSummary: String = "Harmonix C++20 DSP Active",
    val dspScore: String = "15-Band PEQ",
    val isAutoMixActive: Boolean = false,
    val isPlaying: Boolean = false,
    val outputEngineName: String = "Android AudioTrack (Direct HAL)",
    val dacName: String? = null,
) {
    companion object {
        fun buildDefault(
            source: String = "JioSaavn 320kbps (DES-ECB Decrypted)",
            sampleRate: Int = 44100,
            bitDepth: Int = 16,
            eqEnabled: Boolean = true,
            autoMixEnabled: Boolean = false,
            isPlaying: Boolean = true,
        ): SignalPathReport {
            val checks = mutableListOf<PathCheck>()
            checks.add(
                PathCheck(
                    label = "Audio Source",
                    detail = "$source @ ${sampleRate / 1000} kHz / $bitDepth-bit",
                    passed = true,
                )
            )
            checks.add(
                PathCheck(
                    label = "C++20 DSP Engine",
                    detail = if (eqEnabled) "15-Band Parametric EQ + AutoMix Crossover" else "Bit-Perfect Passthrough",
                    passed = true,
                )
            )
            checks.add(
                PathCheck(
                    label = "Output Driver",
                    detail = "Android AudioTrack HAL Direct Stream",
                    passed = true,
                )
            )

            return SignalPathReport(
                checks = checks,
                bitPerfect = !eqEnabled && !autoMixEnabled,
                directToHal = true,
                sourceLabel = source,
                sourceRateHz = sampleRate,
                sourceBitDepth = bitDepth,
                appRateHz = sampleRate,
                outputRateHz = sampleRate,
                dspSummary = if (eqEnabled) "Harmonix C++20 Linkwitz-Riley Engine" else "Bypass (Bit-Perfect)",
                dspScore = if (eqEnabled) "15-Band PEQ" else "—",
                isAutoMixActive = autoMixEnabled,
                isPlaying = isPlaying,
                outputEngineName = "Android AudioTrack HAL",
            )
        }
    }
}
