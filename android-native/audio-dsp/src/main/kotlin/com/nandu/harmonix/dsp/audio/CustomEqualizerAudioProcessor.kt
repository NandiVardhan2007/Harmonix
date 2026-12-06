package com.nandu.harmonix.dsp.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.nandu.harmonix.dsp.core.BiquadFilter
import com.nandu.harmonix.dsp.core.models.ParametricEQ
import com.nandu.harmonix.dsp.core.models.ParametricEQBand
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import timber.log.Timber

@UnstableApi
@SuppressWarnings("Deprecated")
class CustomEqualizerAudioProcessor : AudioProcessor {

  private var sampleRate = 0
  private var channelCount = 0
  private var encoding = C.ENCODING_INVALID
  private var isActive = false
  private var equalizerEnabled = false

  private var inputBuffer: ByteBuffer = EMPTY_BUFFER
  private var outputBuffer: ByteBuffer = EMPTY_BUFFER
  private var inputEnded = false

  private data class EqConfig(
    val enabled: Boolean,
    val filters: List<BiquadFilter>,
    val preampGain: Double,
  )

  @Volatile private var eqConfig = EqConfig(false, emptyList(), 1.0)
  @Volatile private var pendingProfile: ParametricEQ? = null

  companion object {
    private const val TAG = "CustomEqualizerAudioProcessor"
    private val EMPTY_BUFFER: ByteBuffer =
      ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
  }

  @Synchronized
  fun applyProfile(parametricEQ: ParametricEQ) {
    if (sampleRate == 0) {
      Timber.tag(TAG)
        .d(
          "Audio processor not configured yet. Storing profile as pending with ${parametricEQ.bands.size} bands",
        )
      pendingProfile = parametricEQ
      return
    }

    val newGain = 10.0.pow(parametricEQ.preamp / 20.0)
    val newFilters = buildFilters(parametricEQ.bands)
    eqConfig = EqConfig(enabled = true, filters = newFilters, preampGain = newGain)

    Timber.tag(TAG)
      .d("Applied EQ profile with ${newFilters.size} bands and ${parametricEQ.preamp} dB preamp")
  }

  @Synchronized
  fun disable() {
    eqConfig = EqConfig(enabled = false, filters = emptyList(), preampGain = 1.0)
    pendingProfile = null
    Timber.tag(TAG).d("Equalizer disabled")
  }

  fun isEnabled(): Boolean = eqConfig.enabled

  private fun buildFilters(bands: List<ParametricEQBand>): List<BiquadFilter> {
    if (sampleRate == 0) {
      Timber.tag(TAG).w("Cannot create filters: sample rate not set")
      return emptyList()
    }

    return bands
      .filter { it.enabled && it.frequency < sampleRate / 2.0 }
      .map { band ->
        BiquadFilter(
          sampleRate = sampleRate,
          frequency = band.frequency,
          gain = band.gain,
          q = band.q,
          filterType = band.filterType,
        )
      }
  }

  override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
    sampleRate = inputAudioFormat.sampleRate
    channelCount = inputAudioFormat.channelCount
    encoding = inputAudioFormat.encoding

    Timber.tag(TAG)
      .d("Configured: sampleRate=$sampleRate, channels=$channelCount, encoding=$encoding")

    pendingProfile?.let { profile ->
      val newGain = 10.0.pow(profile.preamp / 20.0)
      val newFilters = buildFilters(profile.bands)
      eqConfig = EqConfig(enabled = true, filters = newFilters, preampGain = newGain)
      pendingProfile = null
      Timber.tag(TAG)
        .d("Applied pending profile with ${newFilters.size} bands and ${profile.preamp} dB preamp")
    }

    if (encoding != C.ENCODING_PCM_16BIT || channelCount > 2) {
      val exception = AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
      throw exception
    }

    isActive = true
    return inputAudioFormat
  }

  override fun isActive(): Boolean = isActive

  override fun queueInput(inputBuffer: ByteBuffer) {
    val cfg = eqConfig
    if (!cfg.enabled || (cfg.filters.isEmpty() && cfg.preampGain == 1.0)) {
      val remaining = inputBuffer.remaining()
      if (remaining == 0) return

      if (outputBuffer.capacity() < remaining) {
        outputBuffer = ByteBuffer.allocateDirect(remaining).order(ByteOrder.nativeOrder())
      } else {
        outputBuffer.clear()
      }
      outputBuffer.put(inputBuffer)
      outputBuffer.flip()
      return
    }

    val inputSize = inputBuffer.remaining()
    if (inputSize == 0) {
      return
    }

    if (outputBuffer === EMPTY_BUFFER || outputBuffer === inputBuffer) {
      outputBuffer = ByteBuffer.allocateDirect(inputSize).order(ByteOrder.nativeOrder())
    } else if (outputBuffer.capacity() < inputSize) {
      outputBuffer = ByteBuffer.allocateDirect(inputSize).order(ByteOrder.nativeOrder())
    } else {
      outputBuffer.clear()
    }

    when (encoding) {
      C.ENCODING_PCM_16BIT -> {
        processAudioBuffer16Bit(inputBuffer, outputBuffer, cfg)
      }
      else -> {
        outputBuffer.put(inputBuffer)
      }
    }

    outputBuffer.flip()
  }

  private fun processAudioBuffer16Bit(input: ByteBuffer, output: ByteBuffer, cfg: EqConfig) {
    val sampleCount = input.remaining() / 2
    val activeFilters = cfg.filters
    val activePreamp = cfg.preampGain

    repeat(sampleCount / channelCount) {
      when (channelCount) {
        1 -> {
          val sample = input.getShort().toDouble() / 32768.0
          var processed = sample

          for (i in activeFilters.indices) {
            processed = activeFilters[i].processSample(processed)
          }

          processed *= activePreamp

          val outputSample = (processed * 32768.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
          output.putShort(outputSample)
        }
        2 -> {
          val leftSample = input.getShort().toDouble() / 32768.0
          val rightSample = input.getShort().toDouble() / 32768.0

          var processedLeft = leftSample
          var processedRight = rightSample

          for (i in activeFilters.indices) {
            val filter = activeFilters[i]
            processedLeft = filter.processLeft(processedLeft)
            processedRight = filter.processRight(processedRight)
          }

          processedLeft *= activePreamp
          processedRight *= activePreamp

          val outputLeft = (processedLeft * 32768.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
          val outputRight = (processedRight * 32768.0).coerceIn(-32768.0, 32767.0).toInt().toShort()

          output.putShort(outputLeft)
          output.putShort(outputRight)
        }
        else -> {
          repeat(channelCount) { output.putShort(input.getShort()) }
        }
      }
    }
  }

  override fun getOutput(): ByteBuffer {
    val buffer = outputBuffer
    outputBuffer = EMPTY_BUFFER
    return buffer
  }

  override fun isEnded(): Boolean {
    return inputEnded && outputBuffer.remaining() == 0
  }

  @Deprecated("Deprecated in Java")
  override fun flush() {
    outputBuffer = EMPTY_BUFFER
    inputEnded = false
    eqConfig.filters.forEach { it.reset() }
  }

  override fun reset() {
    @Suppress("DEPRECATION") flush()
    inputBuffer = EMPTY_BUFFER
    sampleRate = 0
    channelCount = 0
    encoding = C.ENCODING_INVALID
    isActive = false
    eqConfig.filters.forEach { it.reset() }
  }

  override fun queueEndOfStream() {
    inputEnded = true
  }
}
