package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track
import javax.inject.Inject
import javax.inject.Singleton

/**
 * YouTube Music source (index 1 in [MusicRepository]). Thin adapter over
 * [YouTubeEngine], exactly as Dart's `YouTubeSearchSource` delegated to
 * `YouTubeMusicSource`.
 */
@Singleton
class YouTubeSearchSource @Inject constructor(
    private val engine: YouTubeEngine,
) : MusicSource {
    override val name = "YouTube"
    override suspend fun search(query: String, limit: Int): List<Track> = engine.search(query, limit)
    override suspend fun trending(limit: Int, forceRefresh: Boolean): List<Track> = engine.trending(limit)
    override suspend fun resolve(track: Track, dataSaver: Boolean): Track = engine.resolve(track)

    /** YouTube's own related/up-next items for a seed track (powers autoplay radio). */
    suspend fun relatedTo(track: Track, limit: Int = 15): List<Track> = engine.relatedTo(track, limit)
}
