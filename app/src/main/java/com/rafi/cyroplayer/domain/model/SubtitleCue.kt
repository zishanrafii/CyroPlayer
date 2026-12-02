package com.rafi.cyroplayer.domain.model

/** One subtitle line with its visible time window, in milliseconds relative to media start. */
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

enum class SubtitlePosition { TOP, MIDDLE, BOTTOM }
