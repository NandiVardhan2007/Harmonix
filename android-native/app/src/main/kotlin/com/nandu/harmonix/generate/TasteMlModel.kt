package com.nandu.harmonix.generate

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nandu.harmonix.db.entities.SongPlayStatsEntity
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val TasteMlWeightsKey = stringPreferencesKey("taste_ml_weights_json_v1")

@Serializable
data class TasteTrackFeatures(
  val title: String,
  val artist: String,
  val genres: List<String> = emptyList(),
  val timeOfDay: String = currentTimeOfDay(),
  val isExplicit: Boolean = false,
)

@Serializable
data class TasteTrainingSample(
  val features: TasteTrackFeatures,
  /** Target preference probability in [0f, 1f]: 1.0 = strong like/replay, 0.0 = skip/exclude. */
  val target: Float,
  val weight: Float = 1.0f,
)

@Serializable
private data class TasteMlWeightsSnapshot(
  val version: Int = TasteMlModel.MODEL_VERSION,
  val sampleCount: Int = 0,
  val stepCount: Int = 0,
  val wLinear: List<Float> = emptyList(),
  val w1: List<Float> = emptyList(),
  val b1: List<Float> = emptyList(),
  val w2: List<Float> = emptyList(),
  val b2: Float = 0f,
  val mLinear: List<Float> = emptyList(),
  val vLinear: List<Float> = emptyList(),
  val mW1: List<Float> = emptyList(),
  val vW1: List<Float> = emptyList(),
  val mW2: List<Float> = emptyList(),
  val vW2: List<Float> = emptyList(),
  val mb2: Float = 0f,
  val vb2: Float = 0f,
)

/**
 * Compact on-device ML taste preference model:
 * - Signed feature hashing into [FEATURE_DIM] dimensions across artist, artist-tokens, title-tokens,
 *   genres, time-of-day affinity pairs, and explicitness.
 * - Hybrid 2-layer residual MLP (`128 -> 16 (LeakyReLU) -> 1`) + L2-regularized direct linear head,
 *   trained online and via periodic mini-epoch passes with Adam updates.
 * - Pure Kotlin/JVM implementation with DataStore persistence so it executes identically on Android
 *   devices and in unit tests without native runtime overhead.
 */
open class TasteMlModel(
  private val dataStore: DataStore<Preferences>? = null,
) {
  private val mutex = Mutex()
  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  private var initialized = false
  private var sampleCount = 0
  private var stepCount = 0

  private val wLinear = FloatArray(FEATURE_DIM)
  private val mLinear = FloatArray(FEATURE_DIM)
  private val vLinear = FloatArray(FEATURE_DIM)

  private val w1 = FloatArray(FEATURE_DIM * HIDDEN_DIM)
  private val b1 = FloatArray(HIDDEN_DIM)
  private val mW1 = FloatArray(FEATURE_DIM * HIDDEN_DIM)
  private val vW1 = FloatArray(FEATURE_DIM * HIDDEN_DIM)

  private val w2 = FloatArray(HIDDEN_DIM)
  private val mW2 = FloatArray(HIDDEN_DIM)
  private var vW2 = FloatArray(HIDDEN_DIM)
  private var b2 = 0f
  private var mb2 = 0f
  private var vb2 = 0f

  init {
    resetWeightsLocked()
  }

  private fun resetWeightsLocked() {
    sampleCount = 0
    stepCount = 0
    wLinear.fill(0f)
    mLinear.fill(0f)
    vLinear.fill(0f)
    mW1.fill(0f)
    vW1.fill(0f)
    mW2.fill(0f)
    vW2.fill(0f)
    b1.fill(0f)
    b2 = 0f
    mb2 = 0f
    vb2 = 0f

    // Deterministic pseudo-random Xavier initialization so model behavior is reproducible.
    var seed = 0x5EED1337L
    val scale1 = sqrt(2.0 / FEATURE_DIM).toFloat() * 0.35f
    for (i in w1.indices) {
      seed = (seed * 6364136223846793005L + 1442695040888963407L)
      val u = ((seed ushr 33).toInt().toFloat() / Int.MAX_VALUE.toFloat()) * 2f - 1f
      w1[i] = u * scale1
    }
    val scale2 = sqrt(2.0 / HIDDEN_DIM).toFloat() * 0.35f
    for (i in w2.indices) {
      seed = (seed * 6364136223846793005L + 1442695040888963407L)
      val u = ((seed ushr 33).toInt().toFloat() / Int.MAX_VALUE.toFloat()) * 2f - 1f
      w2[i] = u * scale2
    }
  }

  suspend fun ensureLoaded() {
    mutex.withLock {
      if (initialized) return
      val raw = runCatching { dataStore?.data?.firstOrNull()?.get(TasteMlWeightsKey) }.getOrNull()
      if (!raw.isNullOrBlank()) {
        runCatching { json.decodeFromString(TasteMlWeightsSnapshot.serializer(), raw) }
          .getOrNull()
          ?.takeIf {
            it.version == MODEL_VERSION &&
              it.wLinear.size == FEATURE_DIM &&
              it.w1.size == FEATURE_DIM * HIDDEN_DIM &&
              it.b1.size == HIDDEN_DIM &&
              it.w2.size == HIDDEN_DIM
          }
          ?.let { snap ->
            sampleCount = snap.sampleCount
            stepCount = snap.stepCount
            snap.wLinear.forEachIndexed { idx, v -> wLinear[idx] = v }
            snap.w1.forEachIndexed { idx, v -> w1[idx] = v }
            snap.b1.forEachIndexed { idx, v -> b1[idx] = v }
            snap.w2.forEachIndexed { idx, v -> w2[idx] = v }
            b2 = snap.b2
            if (snap.mLinear.size == FEATURE_DIM) {
              snap.mLinear.forEachIndexed { idx, v -> mLinear[idx] = v }
            }
            if (snap.vLinear.size == FEATURE_DIM) {
              snap.vLinear.forEachIndexed { idx, v -> vLinear[idx] = v }
            }
            if (snap.mW1.size == FEATURE_DIM * HIDDEN_DIM) {
              snap.mW1.forEachIndexed { idx, v -> mW1[idx] = v }
            }
            if (snap.vW1.size == FEATURE_DIM * HIDDEN_DIM) {
              snap.vW1.forEachIndexed { idx, v -> vW1[idx] = v }
            }
            if (snap.mW2.size == HIDDEN_DIM) {
              snap.mW2.forEachIndexed { idx, v -> mW2[idx] = v }
            }
            if (snap.vW2.size == HIDDEN_DIM) {
              snap.vW2.forEachIndexed { idx, v -> vW2[idx] = v }
            }
            mb2 = snap.mb2
            vb2 = snap.vb2
          }
      }
      initialized = true
    }
  }

  /** Predicts preference probability in `[0f, 1f]` (0.5f = neutral prior). */
  open suspend fun predictAffinity(features: TasteTrackFeatures): Float {
    ensureLoaded()
    val x = encodeFeatures(features)
    return mutex.withLock {
      if (sampleCount == 0) return@withLock 0.5f
      forward(x).prob
    }
  }

  /** Fast batch prediction returning `[0f, 1f]` preference probabilities in input order. */
  open suspend fun predictAffinities(candidates: List<TasteTrackFeatures>): List<Float> {
    if (candidates.isEmpty()) return emptyList()
    ensureLoaded()
    val vectors = candidates.map(::encodeFeatures)
    return mutex.withLock {
      if (sampleCount == 0) {
        List(candidates.size) { 0.5f }
      } else {
        vectors.map { x -> forward(x).prob }
      }
    }
  }

  open suspend fun trainedSampleCount(): Int {
    ensureLoaded()
    return mutex.withLock { sampleCount }
  }

  /** Performs one online gradient step on a live user signal (like, play completion, skip). */
  open suspend fun recordFeedback(
    features: TasteTrackFeatures,
    target: Float,
    weight: Float = 1.0f,
    persist: Boolean = true,
  ) {
    ensureLoaded()
    val x = encodeFeatures(features)
    val clampedTarget = target.coerceIn(0f, 1f)
    val clampedWeight = weight.coerceIn(0.1f, 3.0f)
    mutex.withLock {
      applyAdamStepLocked(x, clampedTarget, clampedWeight, learningRate = ONLINE_LR)
      sampleCount += 1
    }
    if (persist) persistSnapshot()
  }

  /**
   * Trains the model across historical [SongPlayStatsEntity] rows, liked tracks, and excluded tracks.
   * Safe to run repeatedly before generating recommendations; keeps weights calibrated and regularized.
   */
  open suspend fun fitFromHistory(
    stats: List<SongPlayStatsEntity>,
    likedTrackKeys: Set<String>,
    excludedTrackKeys: Set<String>,
    genresByArtist: Map<String, List<String>> = emptyMap(),
    persist: Boolean = true,
  ) =
    withContext(Dispatchers.Default) {
      val now = System.currentTimeMillis()
      val samples = ArrayList<TasteTrainingSample>(stats.size + 16)

      stats.forEach { stat ->
        val normalizedArtists =
          stat.artist.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val artistGenres =
          normalizedArtists.flatMap { artist -> genresByArtist[artist].orEmpty() }.distinct()
        val isLiked = stat.trackKey in likedTrackKeys
        val isExcluded = stat.trackKey in excludedTrackKeys
        val playMinutes = (stat.totalPlayTimeMs.coerceAtLeast(0L) / 60_000.0).toFloat()
        val completions = stat.playCount.coerceAtLeast(0)
        val skips = stat.skipCount.coerceAtLeast(0)

        val engagementScore =
          when {
            isExcluded -> 0.0f
            isLiked && skips <= completions -> 0.96f
            skips >= 2 && completions == 0 && playMinutes < 1.5f -> 0.08f
            else -> {
              val raw = 0.45f + 0.18f * ln(1.0 + playMinutes).toFloat() + 0.12f * completions - 0.18f * skips
              raw.coerceIn(0.12f, 0.94f)
            }
          }

        val ageDays = ((now - stat.lastPlayedAtMillis).coerceAtLeast(0L) / 86_400_000.0).toFloat()
        val recencyWeight = (1.0f / (1.0f + ageDays * 0.08f)).coerceIn(0.35f, 1.5f)
        val strengthWeight =
          when {
            isExcluded || isLiked -> recencyWeight * 1.4f
            else -> recencyWeight * (0.8f + min(completions + skips, 5) * 0.1f)
          }

        samples.add(
          TasteTrainingSample(
            features =
              TasteTrackFeatures(
                title = stat.title,
                artist = stat.artist,
                genres = artistGenres,
                timeOfDay = currentTimeOfDay(),
              ),
            target = engagementScore,
            weight = strengthWeight,
          ),
        )
      }

      if (samples.isEmpty()) return@withContext

      ensureLoaded()
      val encoded =
        samples.map { sample ->
          Triple(encodeFeatures(sample.features), sample.target.coerceIn(0f, 1f), sample.weight.coerceIn(0.1f, 3f))
        }

      mutex.withLock {
        resetWeightsLocked()
        repeat(HISTORY_EPOCHS) { epoch ->
          val lr = HISTORY_LR * (1.0f / (1.0f + epoch * 0.12f))
          // Alternate order across epochs without random dependency for reproducible ranking
          val ordered = if (epoch % 2 == 0) encoded else encoded.asReversed()
          for ((x, y, w) in ordered) {
            applyAdamStepLocked(x, y, w, learningRate = lr)
          }
        }
        sampleCount = encoded.size
      }

      if (persist) persistSnapshot()
    }

  private suspend fun persistSnapshot() {
    val store = dataStore ?: return
    val payload =
      mutex.withLock {
        json.encodeToString(
          TasteMlWeightsSnapshot(
            version = MODEL_VERSION,
            sampleCount = sampleCount,
            stepCount = stepCount,
            wLinear = wLinear.toList(),
            w1 = w1.toList(),
            b1 = b1.toList(),
            w2 = w2.toList(),
            b2 = b2,
            mLinear = mLinear.toList(),
            vLinear = vLinear.toList(),
            mW1 = mW1.toList(),
            vW1 = vW1.toList(),
            mW2 = mW2.toList(),
            vW2 = vW2.toList(),
            mb2 = mb2,
            vb2 = vb2,
          ),
        )
      }
    runCatching { store.edit { prefs -> prefs[TasteMlWeightsKey] = payload } }
  }

  private class ForwardPass(
    val hiddenPre: FloatArray,
    val hiddenAct: FloatArray,
    val prob: Float,
  )

  private fun forward(x: SparseFeatureVector): ForwardPass {
    val hiddenPre = FloatArray(HIDDEN_DIM)
    val hiddenAct = FloatArray(HIDDEN_DIM)

    var linearLogit = b2
    for (idx in 0 until x.size) {
      val dim = x.indices[idx]
      val value = x.values[idx]
      linearLogit += wLinear[dim] * value
    }

    for (h in 0 until HIDDEN_DIM) {
      var sum = b1[h]
      for (idx in 0 until x.size) {
        val dim = x.indices[idx]
        sum += w1[dim * HIDDEN_DIM + h] * x.values[idx]
      }
      hiddenPre[h] = sum
      hiddenAct[h] = if (sum >= 0f) sum else LEAKY_SLOPE * sum
    }

    var mlpLogit = linearLogit
    for (h in 0 until HIDDEN_DIM) {
      mlpLogit += w2[h] * hiddenAct[h]
    }
    return ForwardPass(hiddenPre, hiddenAct, sigmoid(mlpLogit))
  }

  private fun applyAdamStepLocked(
    x: SparseFeatureVector,
    target: Float,
    sampleWeight: Float,
    learningRate: Float,
  ) {
    stepCount += 1
    val pass = forward(x)
    // Binary cross-entropy gradient wrt logit: (prob - target) * weight
    val dLogit = ((pass.prob - target) * sampleWeight).coerceIn(-3f, 3f)

    val beta1 = 0.9f
    val beta2 = 0.999f
    val eps = 1e-6f
    val biasCorr1 = 1f - pow(beta1, stepCount)
    val biasCorr2 = 1f - pow(beta2, stepCount)
    val effectiveLr = learningRate * (sqrt(biasCorr2) / biasCorr1)

    // Backprop through b2
    mb2 = beta1 * mb2 + (1f - beta1) * dLogit
    vb2 = beta2 * vb2 + (1f - beta2) * (dLogit * dLogit)
    b2 -= effectiveLr * mb2 / (sqrt(vb2) + eps)

    // Backprop through w2 & hidden layer
    val dHiddenAct = FloatArray(HIDDEN_DIM)
    for (h in 0 until HIDDEN_DIM) {
      val prevW2 = w2[h]
      dHiddenAct[h] = dLogit * prevW2
      val gW2 = dLogit * pass.hiddenAct[h] + L2_REG * prevW2
      mW2[h] = beta1 * mW2[h] + (1f - beta1) * gW2
      vW2[h] = beta2 * vW2[h] + (1f - beta2) * (gW2 * gW2)
      w2[h] = (prevW2 - effectiveLr * mW2[h] / (sqrt(vW2[h]) + eps)).coerceIn(-4f, 4f)
    }

    val dHiddenPre = FloatArray(HIDDEN_DIM)
    for (h in 0 until HIDDEN_DIM) {
      val deriv = if (pass.hiddenPre[h] >= 0f) 1f else LEAKY_SLOPE
      dHiddenPre[h] = (dHiddenAct[h] * deriv).coerceIn(-2f, 2f)
      b1[h] = (b1[h] - learningRate * 0.5f * dHiddenPre[h]).coerceIn(-2f, 2f)
    }

    // Sparse update on active feature dimensions for both linear residual head & hidden layer
    for (idx in 0 until x.size) {
      val dim = x.indices[idx]
      val xi = x.values[idx]

      val gLin = dLogit * xi + L2_REG * wLinear[dim]
      mLinear[dim] = beta1 * mLinear[dim] + (1f - beta1) * gLin
      vLinear[dim] = beta2 * vLinear[dim] + (1f - beta2) * (gLin * gLin)
      wLinear[dim] =
        (wLinear[dim] - effectiveLr * mLinear[dim] / (sqrt(vLinear[dim]) + eps)).coerceIn(-5f, 5f)

      val baseOffset = dim * HIDDEN_DIM
      for (h in 0 until HIDDEN_DIM) {
        val wIdx = baseOffset + h
        val gW1 = dHiddenPre[h] * xi + L2_REG * w1[wIdx]
        mW1[wIdx] = beta1 * mW1[wIdx] + (1f - beta1) * gW1
        vW1[wIdx] = beta2 * vW1[wIdx] + (1f - beta2) * (gW1 * gW1)
        w1[wIdx] =
          (w1[wIdx] - effectiveLr * 0.75f * mW1[wIdx] / (sqrt(vW1[wIdx]) + eps)).coerceIn(-3f, 3f)
      }
    }
  }

  private class SparseFeatureVector(
    val indices: IntArray,
    val values: FloatArray,
    val size: Int,
  )

  private fun encodeFeatures(features: TasteTrackFeatures): SparseFeatureVector {
    val map = LinkedHashMap<Int, Float>(24)

    fun addSignedFeature(token: String, weight: Float) {
      if (token.isBlank()) return
      val h = fnv1a32(token)
      val dim = (h and Int.MAX_VALUE) % FEATURE_DIM
      val sign = if ((h ushr 31) == 0) 1f else -1f
      map[dim] = (map[dim] ?: 0f) + sign * weight
    }

    val tod = features.timeOfDay.lowercase().ifBlank { currentTimeOfDay() }
    addSignedFeature("tod:$tod", 0.35f)
    addSignedFeature("explicit:${features.isExplicit}", 0.25f)

    val artists =
      features.artist
        .split(",", "&", "feat.", "ft.")
        .map { it.trim().lowercase() }
        .filter { it.length >= 2 }
    for ((idx, artist) in artists.take(4).withIndex()) {
      val artistWeight = if (idx == 0) 1.6f else 1.0f
      addSignedFeature("artist:$artist", artistWeight)
      addSignedFeature("artist_tod:$artist@$tod", 0.55f)
      for (word in tokenize(artist).take(4)) {
        addSignedFeature("atok:$word", 0.45f)
      }
    }

    for (word in tokenize(features.title).take(6)) {
      addSignedFeature("ttok:$word", 0.55f)
      if (artists.isNotEmpty()) {
        addSignedFeature("pair:${artists.first()}|$word", 0.4f)
      }
    }

    for (genre in features.genres.map { it.trim().lowercase() }.filter { it.length >= 2 }.take(5)) {
      addSignedFeature("genre:$genre", 1.1f)
      addSignedFeature("genre_tod:$genre@$tod", 0.4f)
    }

    // L2 normalize so tracks with longer titles/more tags don't dominate magnitude
    var sqSum = 0f
    for (v in map.values) sqSum += v * v
    val norm = max(1f, sqrt(sqSum))

    val indices = IntArray(map.size)
    val values = FloatArray(map.size)
    var i = 0
    for ((dim, v) in map) {
      indices[i] = dim
      values[i] = v / norm
      i++
    }
    return SparseFeatureVector(indices, values, i)
  }

  private fun tokenize(text: String): List<String> =
    text
      .lowercase()
      .split(TOKEN_SPLIT_REGEX)
      .filter { it.length >= 2 && it !in STOP_WORDS }

  private fun fnv1a32(value: String): Int {
    var hash = -0x7ee3623b // 0x811c9dc5
    for (ch in value) {
      hash = hash xor ch.code
      hash *= 0x01000193
    }
    return hash
  }

  private fun sigmoid(z: Float): Float {
    val clamped = z.coerceIn(-12f, 12f)
    return (1.0 / (1.0 + exp(-clamped.toDouble()))).toFloat()
  }

  private fun pow(base: Float, exponent: Int): Float {
    var res = 1f
    val cap = min(exponent, 512)
    repeat(cap) { res *= base }
    return res
  }

  companion object {
    const val MODEL_VERSION = 1
    internal const val FEATURE_DIM = 128
    internal const val HIDDEN_DIM = 16
    private const val LEAKY_SLOPE = 0.1f
    private const val L2_REG = 0.002f
    private const val ONLINE_LR = 0.08f
    private const val HISTORY_LR = 0.055f
    private const val HISTORY_EPOCHS = 10

    private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")
    private val STOP_WORDS = setOf("the", "and", "for", "with", "feat", "remix", "version", "mix", "edit")
  }
}
