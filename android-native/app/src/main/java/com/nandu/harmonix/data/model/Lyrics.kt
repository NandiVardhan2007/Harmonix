package com.nandu.harmonix.data.model

/**
 * A single lyric line with an optional LRC-style sync timestamp. Ported from
 * `lib/models/lyrics.dart` (`LyricLine`). [timeMs] is the line's start time in
 * milliseconds (0 for un-synced/plain lyrics).
 */
data class LyricLine(val timeMs: Long, val text: String) {
    fun withOffset(offsetMs: Int): LyricLine =
        LyricLine((timeMs + offsetMs).coerceIn(0L, 86_400_000L), text)
}

/**
 * Parsed lyrics with optional LRC sync timestamps and offset calibration.
 * Direct port of the Dart `Lyrics` class — parsing, binary-search line lookup,
 * and offset shifting are byte-for-byte faithful so sync behaviour matches.
 */
data class Lyrics(
    val lines: List<LyricLine>,
    val synced: Boolean,
    val plain: String? = null,
    val provider: String = "LRCLib",
    val offsetMs: Int = 0,
) {
    /** Returns a copy shifted by [offset] ms (no-op for un-synced lyrics). */
    fun withOffset(offset: Int): Lyrics {
        if (!synced) return this
        return copy(
            lines = lines.map { it.withOffset(offset) },
            offsetMs = offsetMs + offset,
        )
    }

    /** Index of the line active at [positionMs], or -1 if none. Binary search. */
    fun indexAt(positionMs: Long): Int {
        if (!synced || lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].timeMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    companion object {
        // [mm:ss] or [mm:ss.xx] / [mm:ss:xx] — mirrors the Dart RegExp.
        private val TAG = Regex("""\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

        /**
         * Parse raw LRC (or plain) text into a [Lyrics]. If no timestamps are found the
         * result is un-synced with every line at time 0. Faithful to `Lyrics.parse`.
         */
        fun parse(raw: String, provider: String = "LRCLib", offsetMs: Int = 0): Lyrics {
            val lines = mutableListOf<LyricLine>()
            val plainLines = mutableListOf<String>()

            for (line in raw.split("\n")) {
                val matches = TAG.findAll(line).toList()
                if (matches.isEmpty()) {
                    val t = line.trim()
                    if (t.isNotEmpty()) plainLines.add(t)
                    continue
                }
                val text = line.replace(TAG, "").trim()
                if (text.isEmpty()) continue
                for (m in matches) {
                    val min = m.groupValues[1].toInt()
                    val sec = m.groupValues[2].toInt()
                    val msRaw = m.groupValues[3]
                    val ms = when {
                        msRaw.isEmpty() -> 0
                        msRaw.length == 3 -> msRaw.toInt()
                        msRaw.length == 2 -> msRaw.toInt() * 10
                        else -> msRaw.toInt() * 100
                    }
                    val initialMs = (min * 60_000L + sec * 1000L + ms + offsetMs)
                        .coerceIn(0L, 86_400_000L)
                    lines.add(LyricLine(initialMs, text))
                    plainLines.add(text)
                }
            }

            lines.sortBy { it.timeMs }

            if (lines.isEmpty()) {
                return Lyrics(
                    lines = plainLines.map { LyricLine(0L, it) },
                    synced = false,
                    plain = plainLines.joinToString("\n"),
                    provider = provider,
                    offsetMs = offsetMs,
                )
            }
            return Lyrics(
                lines = lines,
                synced = true,
                plain = plainLines.joinToString("\n"),
                provider = provider,
                offsetMs = offsetMs,
            )
        }
    }
}
