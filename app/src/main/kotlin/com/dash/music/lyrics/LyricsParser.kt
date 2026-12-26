package com.dash.music.lyrics

import com.dash.music.data.LyricLine
import com.dash.music.data.LyricsData

object LyricsParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(rawText: String, source: String): LyricsData? {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return null

        val syncedLines = ArrayList<LyricLine>()
        val plainLines = ArrayList<LyricLine>()

        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val text = line.replace(TIMESTAMP_REGEX, "").trim()
                if (text.isNotEmpty()) {
                    for (match in matches) {
                        val min = match.groupValues[1].toLongOrNull() ?: 0L
                        val sec = match.groupValues[2].toLongOrNull() ?: 0L
                        val fracStr = match.groupValues.getOrNull(3).orEmpty()
                        val ms = when (fracStr.length) {
                            0 -> 0L
                            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                            else -> fracStr.take(3).toLongOrNull() ?: 0L
                        }
                        syncedLines.add(LyricLine(min * 60_000L + sec * 1_000L + ms, text))
                    }
                }
            } else if (!line.startsWith("[")) {
                plainLines.add(LyricLine(0L, line))
            }
        }

        return if (syncedLines.isNotEmpty()) {
            syncedLines.sortBy { it.timeMs }
            LyricsData(lines = syncedLines, isSynced = true, source = source)
        } else if (plainLines.isNotEmpty()) {
            LyricsData(lines = plainLines, isSynced = false, source = source)
        } else {
            null
        }
    }

    fun findActiveLineIndex(lyrics: LyricsData, positionMs: Long): Int {
        if (!lyrics.isSynced || lyrics.lines.isEmpty()) return -1
        var low = 0
        var high = lyrics.lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lyrics.lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
