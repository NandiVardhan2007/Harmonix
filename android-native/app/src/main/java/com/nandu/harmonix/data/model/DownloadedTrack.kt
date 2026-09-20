package com.nandu.harmonix.data.model

import kotlinx.serialization.Serializable

/**
 * A track that has been downloaded for offline playback. Ported from
 * `lib/models/downloaded_track.dart`. Metadata (cover, lyrics) is stored
 * alongside the audio in a hidden `.harmonix_meta/` directory.
 */
@Serializable
data class DownloadedTrack(
    val track: Track,
    val localAudioPath: String,
    val localImagePath: String? = null,
    val localLyricsPath: String? = null,
    val fileSizeBytes: Long = 0,
    /** Epoch millis when the download completed. */
    val downloadedAt: Long = 0,
)
