package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cross-source YouTube fallback seam used by [SaavnSource] (Saavn search with 0
 * results, and stream-resolution when DES + auth-token both fail) and by
 * [com.nandu.harmonix.playback.PlaybackManager] (one-shot recovery on a playback
 * error for a non-YouTube track).
 *
 * Backed by [YouTubeEngine] since Stage 4 — the same NewPipe engine that powers
 * [YouTubeSearchSource], mirroring how Dart's `SaavnSource` held its own
 * `YouTubeMusicSource` for fallback.
 */
interface YouTubeFallback {
    suspend fun search(query: String, limit: Int): List<Track>
    suspend fun searchAndResolve(query: String, original: Track): Track?
}

@Singleton
class YouTubeFallbackImpl @Inject constructor(
    private val engine: YouTubeEngine,
) : YouTubeFallback {
    override suspend fun search(query: String, limit: Int): List<Track> = engine.search(query, limit)
    override suspend fun searchAndResolve(query: String, original: Track): Track? =
        engine.searchAndResolve(query, original)
}
