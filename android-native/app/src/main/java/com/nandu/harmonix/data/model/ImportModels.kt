package com.nandu.harmonix.data.model

/**
 * A parsed row from an imported playlist (link, file, or pasted text) awaiting
 * cross-source matching. Ports `SpotifyImportItem` (`spotify_import_service.dart`) — shared
 * by the Spotify/YouTube importers and the file parser.
 */
data class ImportItem(
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUrl: String? = null,
    /** YouTube video id, when the source was a YouTube playlist. */
    val youtubeId: String? = null,
    val durationMs: Long? = null,
)

/**
 * The result of parsing an import source. Ports `SpotifyImportResult`/`YouTubeImportResult`.
 */
data class ImportResult(
    val playlistName: String,
    val description: String? = null,
    val coverUrl: String? = null,
    val items: List<ImportItem> = emptyList(),
)
