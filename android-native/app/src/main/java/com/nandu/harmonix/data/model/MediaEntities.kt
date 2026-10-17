package com.nandu.harmonix.data.model

import kotlinx.serialization.Serializable

/**
 * An online curated or trending playlist fetched from streaming APIs (e.g. JioSaavn or YouTube).
 */
@Serializable
data class OnlinePlaylist(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val songCount: Int = 0,
    val language: String? = null,
    val source: String = "saavn",
    val description: String? = null,
)

/**
 * Detailed online playlist containing its full tracklist.
 */
@Serializable
data class OnlinePlaylistDetails(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val tracks: List<Track> = emptyList(),
    val fanCount: String? = null,
    val source: String = "saavn",
)

/**
 * A podcast or talk show entity.
 */
@Serializable
data class PodcastShow(
    val id: String,
    val title: String,
    val publisher: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val totalEpisodes: Int = 0,
    val seasonNumber: Int = 1,
    val source: String = "saavn",
)

/**
 * A single podcast episode. Can be converted to [Track] for seamless playback.
 */
@Serializable
data class PodcastEpisode(
    val id: String,
    val showId: String,
    val showTitle: String,
    val title: String,
    val description: String? = null,
    val durationMs: Long? = null,
    val releaseDate: String? = null,
    val imageUrl: String? = null,
    val streamUrl: String? = null,
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artist = showTitle,
        album = "Podcast",
        imageUrl = imageUrl,
        streamUrl = streamUrl,
        durationMs = durationMs,
        source = Track.SOURCE_SAAVN,
    )
}
