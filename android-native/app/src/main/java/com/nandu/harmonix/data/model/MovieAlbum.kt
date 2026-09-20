package com.nandu.harmonix.data.model

import kotlinx.serialization.Serializable

/**
 * A JioSaavn album / movie soundtrack. Ported from `lib/models/album.dart`
 * (class `MovieAlbum`). Images are upgraded to 500x500 at parse time by the source.
 */
@Serializable
data class MovieAlbum(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val imageUrl: String? = null,
    val year: String? = null,
    val language: String? = null,
    val songCount: Int = 0,
    val musicDirector: String? = null,
    val tracks: List<Track> = emptyList(),
)
