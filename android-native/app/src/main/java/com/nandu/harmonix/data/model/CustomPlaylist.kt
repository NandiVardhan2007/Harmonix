package com.nandu.harmonix.data.model

import kotlinx.serialization.Serializable

/**
 * A user-created playlist. Ported from the `CustomPlaylist` class defined inside
 * `lib/providers/library_provider.dart`.
 *
 * [id] is the creation timestamp in millis (as a string), matching the Flutter app
 * (`'${DateTime.now().millisecondsSinceEpoch}'`). [createdAt] is stored as epoch
 * millis rather than the Dart ISO-8601 string — the native store is independent, so
 * there is no cross-app JSON to stay byte-compatible with; only the shape needs to
 * round-trip within this app.
 */
@Serializable
data class CustomPlaylist(
    val id: String,
    val name: String,
    val tracks: List<Track> = emptyList(),
    val createdAt: Long = 0L,
    /** Optional user-written description shown on the playlist header. */
    val description: String = "",
    /** Optional chosen cover art URL; when null the first track's artwork is used. */
    val coverUrl: String? = null,
    /** Optional parent [PlaylistFolder] id; null means the playlist sits at the library root. */
    val folderId: String? = null,
    /** True when this playlist was imported/saved from an online curated source (e.g. JioSaavn). */
    val isOnline: Boolean = false,
)

/**
 * A named grouping of playlists (Spotify "folders"). Purely organisational: a folder holds
 * no tracks itself — playlists reference it by [id] via [CustomPlaylist.folderId]. Stored
 * locally alongside playlists. [id] is the creation timestamp in millis, as a string.
 */
@Serializable
data class PlaylistFolder(
    val id: String,
    val name: String,
    val createdAt: Long = 0L,
)
