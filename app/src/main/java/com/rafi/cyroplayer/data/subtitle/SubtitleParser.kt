package com.rafi.cyroplayer.data.subtitle

import com.rafi.cyroplayer.domain.model.SubtitleCue
import java.util.Locale

/**
 * Parses the subtitle formats worth supporting without a heavyweight external library:
 * SRT and WebVTT (both simple, widely used) and a best-effort reading of ASS/SSA
 * (dialogue text only — karaoke timing, positioning and styling tags are stripped, not
 * rendered, since a full ASS renderer is out of scope). Bitmap-based formats (PGS, VobSub
 * .SUB/.IDX) aren't text and can't be parsed this way — those aren't supported.
 */
object SubtitleParser {

    fun parse(fileName: String, content: String): List<SubtitleCue> {
        val lower = fileName.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".srt") -> parseSrt(content)
            lower.endsWith(".vtt") -> parseVtt(content)
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> parseAss(content)
            else -> runCatching { parseSrt(content) }.getOrElse { parseVtt(content) }
        }.sortedBy { it.startMs }
    }

    private fun parseSrt(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val blocks = content.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
        val timeRegex = Regex(
            """(\d{2}:\d{2}:\d{2}[,.]\d{3})\s*-->\s*(\d{2}:\d{2}:\d{2}[,.]\d{3})"""
        )
        for (block in blocks) {
            val lines = block.trim().lines()
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex == -1) continue
            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val start = parseSrtTime(match.groupValues[1])
            val end = parseSrtTime(match.groupValues[2])
            val text = lines.drop(timeLineIndex + 1).joinToString("\n").stripTags()
            if (text.isNotBlank()) cues += SubtitleCue(start, end, text)
        }
        return cues
    }

    private fun parseVtt(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val blocks = content.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
        val timeRegex = Regex(
            """(\d{2}:)?(\d{2}:\d{2}[.,]\d{3})\s*-->\s*(\d{2}:)?(\d{2}:\d{2}[.,]\d{3})"""
        )
        for (block in blocks) {
            val lines = block.trim().lines()
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex == -1) continue
            val line = lines[timeLineIndex]
            val parts = line.split("-->")
            if (parts.size != 2) continue
            val start = parseVttTime(parts[0].trim())
            val end = parseVttTime(parts[1].trim().substringBefore(" "))
            val text = lines.drop(timeLineIndex + 1).joinToString("\n").stripTags()
            if (text.isNotBlank()) cues += SubtitleCue(start, end, text)
        }
        return cues
    }

    /** Reads only the Dialogue: lines' Text field; styling/karaoke override tags are stripped. */
    private fun parseAss(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        content.lineSequence().forEach { rawLine ->
            if (!rawLine.startsWith("Dialogue:")) return@forEach
            // Format: Dialogue: Layer,Start,End,Style,Name,MarginL,MarginR,MarginV,Effect,Text
            val fields = rawLine.removePrefix("Dialogue:").split(",", limit = 10)
            if (fields.size < 10) return@forEach
            val start = parseAssTime(fields[1].trim())
            val end = parseAssTime(fields[2].trim())
            val text = fields[9]
                .replace("\\N", "\n")
                .replace(Regex("""\{[^}]*}"""), "") // strip {\...} override tags
                .trim()
            if (text.isNotBlank()) cues += SubtitleCue(start, end, text)
        }
        return cues
    }

    private fun String.stripTags(): String =
        replace(Regex("<[^>]*>"), "").trim() // strip <b>, <i>, <font ...> etc.

    private fun parseSrtTime(raw: String): Long {
        val normalized = raw.replace(',', '.')
        val (hms, millis) = normalized.split(".")
        val parts = hms.split(":").map { it.toLong() }
        return (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000 + millis.toLong()
    }

    private fun parseVttTime(raw: String): Long {
        val normalized = raw.replace(',', '.')
        val (hms, millis) = normalized.split(".")
        val parts = hms.split(":").map { it.toLong() }
        return if (parts.size == 3) {
            (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000 + millis.toLong()
        } else {
            (parts[0] * 60 + parts[1]) * 1000 + millis.toLong()
        }
    }

    private fun parseAssTime(raw: String): Long {
        // h:mm:ss.cs (centiseconds)
        val parts = raw.split(":")
        val hours = parts[0].toLong()
        val minutes = parts[1].toLong()
        val (seconds, centis) = parts[2].split(".")
        return (hours * 3600 + minutes * 60 + seconds.toLong()) * 1000 + centis.toLong() * 10
    }
}
