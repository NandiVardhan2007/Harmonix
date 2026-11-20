package com.nandu.harmonix.playback

/**
 * JNI bindings to the native C++20 audiophile audio engine (`libharmonix_audio.so`).
 */
object HarmonixNativeAudio {

    init {
        runCatching {
            System.loadLibrary("harmonix_audio")
        }
    }

    /**
     * Initializes the dual-deck spectral crossover at [sampleRate] (default 44100Hz).
     */
    external fun initAutoMix(sampleRate: Float)

    /**
     * Processes dual-deck automix transition with 120Hz/2500Hz Linkwitz-Riley spectral splitting.
     *
     * @param deckA Interleaved stereo float PCM for outgoing track.
     * @param deckB Interleaved stereo float PCM for incoming track.
     * @param mixedOut Output buffer receiving the mixed, soft-saturated stereo stream.
     * @param numFrames Number of stereo frames.
     * @param progress Crossfade transition progress from 0.0f (deck A) to 1.0f (deck B).
     * @param spectralSweeps True to execute sub-bass swap and frequency sweeps.
     */
    external fun processAutoMix(
        deckA: FloatArray?,
        deckB: FloatArray?,
        mixedOut: FloatArray,
        numFrames: Int,
        progress: Float,
        spectralSweeps: Boolean,
    )

    /**
     * Publishes 15-band parametric equalizer configuration to the atomic C++ engine.
     */
    external fun publishEq(
        enabled: Boolean,
        preampDb: Float,
        types: IntArray,
        frequencies: FloatArray,
        gains: FloatArray,
        qs: FloatArray,
        count: Int,
    )
}
