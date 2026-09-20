package com.nandu.harmonix.data.source

import com.nandu.harmonix.data.model.ImportItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Parses raw playlist text (pasted, or read from a .csv/.txt/.m3u/.json file) into
 * [ImportItem]s ready for cross-source matching. Direct port of `PlaylistFileParser`.
 * Order of attempts: JSON → CSV (Exportify-style) → M3U/M3U8 → plain line-by-line.
 * Pure/side-effect-free — the caller supplies the string.
 */
object PlaylistFileParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val LEADING_NUMBER = Regex("^\\d+[.\\-):]\\s*")

    fun parse(content: String, defaultAlbum: String = "Imported Playlist"): List<ImportItem> {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return emptyList()

        // 1. JSON.
        if ((trimmed.startsWith("[") && trimmed.endsWith("]")) ||
            (trimmed.startsWith("{") && trimmed.endsWith("}"))
        ) {
            runCatching {
                val decoded = json.parseToJsonElement(trimmed)
                val list: JsonArray? = when (decoded) {
                    is JsonArray -> decoded
                    is JsonObject -> (decoded["tracks"] ?: decoded["items"] ?: decoded["songs"]) as? JsonArray
                    else -> null
                }
                if (list != null && list.isNotEmpty()) {
                    val items = ArrayList<ImportItem>()
                    for (entry in list) {
                        val o = entry as? JsonObject ?: continue
                        val title = pick(o, "title", "track", "name", "track_name", "Track Name")?.trim()
                        val artist = pick(o, "artist", "artists", "artist_name", "Artist Name(s)")?.trim()
                        val album = pick(o, "album", "album_name", "Album Name")?.trim()
                        if (!title.isNullOrEmpty()) {
                            items.add(
                                ImportItem(
                                    title = title,
                                    artist = if (!artist.isNullOrEmpty()) artist else "Unknown Artist",
                                    album = album ?: defaultAlbum,
                                ),
                            )
                        }
                    }
                    if (items.isNotEmpty()) return items
                }
            }
        }

        val lines = trimmed.split(Regex("\\r\\n|\\r|\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        // 2. CSV (Exportify: Track Name,Artist Name(s),Album Name).
        val firstLine = lines.first().lowercase()
        val isCsvHeader = firstLine.contains("track name") || firstLine.contains("artist") ||
            firstLine.contains("title") || firstLine.contains("song")
        if (isCsvHeader || (lines.size > 1 && lines.first().contains(","))) {
            val csv = parseCsv(lines, defaultAlbum)
            if (csv.isNotEmpty()) return csv
        }

        // 3. M3U / M3U8.
        if (lines.any { it.startsWith("#EXTINF:") }) {
            val m3u = parseM3u(lines, defaultAlbum)
            if (m3u.isNotEmpty()) return m3u
        }

        // 4. Plain line-by-line.
        return parsePlainLines(lines, defaultAlbum)
    }

    private fun pick(o: JsonObject, vararg keys: String): String? {
        for (k in keys) (o[k] as? JsonPrimitive)?.contentOrNull?.let { if (it.isNotEmpty()) return it }
        return null
    }

    private fun parseCsv(lines: List<String>, defaultAlbum: String): List<ImportItem> {
        val items = ArrayList<ImportItem>()
        if (lines.isEmpty()) return items

        val header = splitCsvLine(lines.first().lowercase())
        var titleIdx = -1
        var artistIdx = -1
        var albumIdx = -1
        for (i in header.indices) {
            val h = header[i]
            if (titleIdx == -1 && (h.contains("track name") || h.contains("title") || h.contains("song name") || h == "track" || h == "name")) {
                titleIdx = i
            } else if (artistIdx == -1 && (h.contains("artist") || h.contains("performer") || h.contains("singer"))) {
                artistIdx = i
            } else if (albumIdx == -1 && (h.contains("album") || h.contains("release"))) {
                albumIdx = i
            }
        }

        val startIndex = if (titleIdx != -1 || artistIdx != -1) 1 else 0
        if (titleIdx == -1) titleIdx = 0
        if (artistIdx == -1) artistIdx = 1

        for (i in startIndex until lines.size) {
            val tokens = splitCsvLine(lines[i])
            if (tokens.isEmpty()) continue
            var title = if (titleIdx < tokens.size) tokens[titleIdx].trim() else ""
            var artist = "Unknown Artist"
            var album: String? = null
            if (artistIdx < tokens.size) tokens[artistIdx].trim().takeIf { it.isNotEmpty() }?.let { artist = it }
            if (albumIdx != -1 && albumIdx < tokens.size) tokens[albumIdx].trim().takeIf { it.isNotEmpty() }?.let { album = it }
            if (title.isNotEmpty() && title.lowercase() != "track name" && title.lowercase() != "title") {
                items.add(ImportItem(title = title, artist = artist, album = album ?: defaultAlbum))
            }
        }
        return items
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = ArrayList<String>()
        val buffer = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        buffer.append('"'); i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result.add(buffer.toString().trim()); buffer.clear()
                }
                else -> buffer.append(c)
            }
            i++
        }
        result.add(buffer.toString().trim())
        return result
    }

    private fun parseM3u(lines: List<String>, defaultAlbum: String): List<ImportItem> {
        val items = ArrayList<ImportItem>()
        for (line in lines) {
            if (line.startsWith("#EXTINF:")) {
                val commaIdx = line.indexOf(',')
                if (commaIdx != -1 && commaIdx < line.length - 1) {
                    parseSingleLine(line.substring(commaIdx + 1).trim(), defaultAlbum)?.let { items.add(it) }
                }
            }
        }
        return items
    }

    private fun parsePlainLines(lines: List<String>, defaultAlbum: String): List<ImportItem> {
        val items = ArrayList<ImportItem>()
        for (line in lines) {
            if (line.startsWith("#") || line.startsWith("//")) continue
            parseSingleLine(line, defaultAlbum)?.let { items.add(it) }
        }
        return items
    }

    private fun parseSingleLine(line: String, defaultAlbum: String): ImportItem? {
        var raw = line.trim()
        if (raw.isEmpty()) return null
        raw = raw.replaceFirst(LEADING_NUMBER, "")

        fun item(title: String, artist: String) = ImportItem(
            title = title,
            artist = artist.ifEmpty { "Unknown Artist" },
            album = defaultAlbum,
        )

        return when {
            raw.contains(" - ") -> {
                val parts = raw.split(" - ")
                val title = parts[0].trim()
                val artist = parts.drop(1).joinToString(" - ").trim()
                if (title.isNotEmpty()) item(title, artist) else null
            }
            raw.contains(" | ") -> {
                val parts = raw.split(" | ")
                val title = parts[0].trim()
                val artist = parts.drop(1).joinToString(" ").trim()
                if (title.isNotEmpty()) item(title, artist) else null
            }
            raw.contains(" by ") -> {
                val parts = raw.split(" by ")
                val title = parts[0].trim()
                val artist = parts.drop(1).joinToString(" by ").trim()
                if (title.isNotEmpty()) item(title, artist) else null
            }
            raw.contains("\t") -> {
                val parts = raw.split("\t")
                val title = parts[0].trim()
                val artist = if (parts.size > 1) parts[1].trim() else "Unknown Artist"
                if (title.isNotEmpty()) item(title, artist) else null
            }
            else -> ImportItem(title = raw, artist = "Unknown Artist", album = defaultAlbum)
        }
    }
}
