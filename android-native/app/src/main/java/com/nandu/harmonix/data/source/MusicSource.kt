package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.Track

/**
 * A pluggable music backend. Ported from the abstract `MusicSource` in
 * `lib/services/music_sources.dart`. [resolve] turns a lightweight/encrypted
 * track reference into one with a playable http(s) [Track.streamUrl].
 */
interface MusicSource {
    val name: String
    suspend fun search(query: String, limit: Int = 20): List<Track>
    suspend fun trending(limit: Int = 20, forceRefresh: Boolean = false): List<Track>
    suspend fun newReleases(limit: Int = 20, forceRefresh: Boolean = false): List<Track> = emptyList()
    suspend fun resolve(track: Track, dataSaver: Boolean = false): Track = track
}

/** HTML entity decode used by all sources. Mirrors the Dart `_decodeHtml`. */
fun decodeHtml(text: String): String = text
    .replace("&quot;", "\"")
    .replace("&#039;", "'")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .trim()
