package com.nandu.harmonix.data.model

import kotlinx.serialization.Serializable

/**
 * A playable track from any source. Ported from `lib/models/track.dart`.
 *
 * [source] is one of [SOURCE_SAAVN], [SOURCE_YOUTUBE], [SOURCE_AUDIUS].
 *
 * IMPORTANT: equality is defined on (id, source, streamUrl) — NOT the whole object —
 * exactly as the Flutter `operator==`/`hashCode`. Queue de-duplication and
 * "currently playing" checks depend on this contract.
 */
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val imageUrl: String? = null,
    val streamUrl: String? = null,
    val source: String = SOURCE_SAAVN,
    /** Track length in milliseconds, or null if unknown. */
    val durationMs: Long? = null,
    val year: String? = null,
    val singers: String? = null,
    val composers: String? = null,
    val lyricists: String? = null,
    val label: String? = null,
    val copyright: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Track) return false
        return id == other.id && source == other.source && streamUrl == other.streamUrl
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + source.hashCode()
        result = 31 * result + (streamUrl?.hashCode() ?: 0)
        return result
    }

    companion object {
        const val SOURCE_SAAVN = "saavn"
        const val SOURCE_YOUTUBE = "youtube"
        const val SOURCE_AUDIUS = "audius"
        const val SOURCE_LOCAL = "local"
    }
}
