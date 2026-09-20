package com.nandu.harmonix.data.source

import android.content.Context
import com.nandu.harmonix.data.model.CustomPlaylist
import com.nandu.harmonix.data.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backup & restore. Ports `BackupRestoreService`. Exports the user's playlists, liked
 * songs and playback history to a portable JSON document, restores from one, and does
 * M3U8 playlist export/parse.
 *
 * Unlike the Flutter version — which read/wrote raw SharedPreferences `StringList`s and
 * had a history-key mismatch that never round-tripped — this drives the native
 * [LibraryRepository]/[HistoryRepository] directly, so a restore updates live in-memory
 * state (no app restart needed) and history actually survives the trip. The JSON schema
 * (`_meta`/`playlists`/`likedTracks`/`history`) is kept so exports read the same.
 */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val history: HistoryRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val plain = Json { ignoreUnknownKeys = true }

    /** Comprehensive JSON backup string. Ports `generateJsonBackup`. */
    suspend fun generateJsonBackup(): String = withContext(Dispatchers.IO) {
        val playlists = plain.parseToJsonElement(library.playlistsJson()) as? JsonArray ?: JsonArray(emptyList())
        val liked = plain.parseToJsonElement(library.likedJson()) as? JsonArray ?: JsonArray(emptyList())
        val historyArr = plain.parseToJsonElement(history.historyJson()) as? JsonArray ?: JsonArray(emptyList())
        val doc = buildJsonObject {
            put(
                "_meta",
                buildJsonObject {
                    put("app", APP_IDENTIFIER)
                    put("version", SCHEMA_VERSION)
                    put("exportedAt", iso8601Now())
                },
            )
            put("playlists", playlists)
            put("likedTracks", liked)
            put("history", historyArr)
        }
        json.encodeToString(JsonObject.serializer(), doc)
    }

    /** Restore library state from a JSON backup string. Ports `restoreFromJson`. */
    suspend fun restoreFromJson(jsonStr: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val data = plain.parseToJsonElement(jsonStr) as? JsonObject ?: return@withContext false
            val playlists = (data["playlists"] as? JsonArray)?.let {
                plain.decodeFromString(ListSerializer(CustomPlaylist.serializer()), it.toString())
            }
            val liked = (data["likedTracks"] as? JsonArray)?.let {
                plain.decodeFromString(ListSerializer(Track.serializer()), it.toString())
            }
            library.restoreCollections(liked, playlists)
            (data["history"] as? JsonArray)?.let {
                runCatching {
                    history.restore(plain.decodeFromString(ListSerializer(Track.serializer()), it.toString()))
                }
            }
            true
        }.getOrDefault(false)
    }

    /** Export a track list to M3U8. Ports `exportPlaylistToM3u`. */
    fun exportPlaylistToM3u(playlistTitle: String, tracks: List<Track>): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        sb.appendLine("#PLAYLIST:$playlistTitle")
        sb.appendLine("#HARMONIX-EXPORTED-AT:${iso8601Now()}")
        sb.appendLine()
        for (t in tracks) {
            val durationSec = (t.durationMs ?: 0L) / 1000
            sb.appendLine("#EXTINF:$durationSec,${t.artist} - ${t.title}")
            if (!t.album.isNullOrEmpty()) sb.appendLine("#EXTALB:${t.album}")
            if (!t.imageUrl.isNullOrEmpty()) sb.appendLine("#EXTALBUMARTURL:${t.imageUrl}")
            sb.appendLine(t.streamUrl ?: "https://www.youtube.com/watch?v=${t.id}")
            sb.appendLine()
        }
        return sb.toString()
    }

    /** Parse an M3U/M3U8 string into tracks. Ports `parseM3u`. */
    fun parseM3u(content: String): List<Track> {
        val tracks = ArrayList<Track>()
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var artUrl: String? = null
        var durationSec = 0

        for (rawLine in content.split("\n")) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF:") -> {
                    val commaIdx = line.indexOf(',')
                    if (commaIdx != -1) {
                        durationSec = line.substring(8, commaIdx).trim().toIntOrNull() ?: 0
                        val artistTitle = line.substring(commaIdx + 1).trim()
                        val parts = artistTitle.split(" - ")
                        if (parts.size >= 2) {
                            artist = parts[0].trim()
                            title = parts.drop(1).joinToString(" - ").trim()
                        } else {
                            title = artistTitle
                            artist = "Unknown Artist"
                        }
                    }
                }
                line.startsWith("#EXTALB:") -> album = line.substring(8).trim()
                line.startsWith("#EXTALBUMARTURL:") -> artUrl = line.substring(16).trim()
                !line.startsWith("#") -> {
                    if (title != null) {
                        tracks.add(
                            Track(
                                id = "m3u_${tracks.size}_${System.currentTimeMillis()}",
                                title = title!!,
                                artist = artist ?: "Unknown Artist",
                                album = album,
                                imageUrl = artUrl,
                                streamUrl = if (line.startsWith("http")) line else null,
                                source = "m3u",
                                durationMs = durationSec * 1000L,
                            ),
                        )
                    }
                    title = null; artist = null; album = null; artUrl = null; durationSec = 0
                }
            }
        }
        return tracks
    }

    /** Write backup content to the app's files dir. Ports `saveBackupToFile`. */
    suspend fun saveBackupToFile(content: String, extension: String = "json"): File = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "harmonix_backup_${System.currentTimeMillis()}.$extension")
        file.writeText(content)
        file
    }

    private fun iso8601Now(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date())

    private companion object {
        const val APP_IDENTIFIER = "Harmonix Music Backup"
        const val SCHEMA_VERSION = "1.0"
    }
}
