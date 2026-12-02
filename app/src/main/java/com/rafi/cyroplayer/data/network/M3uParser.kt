package com.rafi.cyroplayer.data.network

import com.rafi.cyroplayer.domain.model.IptvChannel

/**
 * Parses M3U/M3U8 IPTV playlists. Supports the common #EXTINF attributes
 * (tvg-logo, group-title) that most IPTV providers include, falling back to just the
 * URL + a generated title for bare playlists.
 */
object M3uParser {

    private val attrRegex = Regex("""([a-zA-Z-]+)="([^"]*)"""")

    fun parse(content: String): List<IptvChannel> {
        val lines = content.lines()
        val channels = mutableListOf<IptvChannel>()
        var pendingTitle: String? = null
        var pendingLogo: String? = null
        var pendingGroup: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line).associate { it.groupValues[1] to it.groupValues[2] }
                    pendingLogo = attrs["tvg-logo"]
                    pendingGroup = attrs["group-title"]
                    // Title is whatever follows the last comma on the EXTINF line.
                    pendingTitle = line.substringAfterLast(",").trim().ifBlank { null }
                }
                line.startsWith("#") -> {
                    // Other directives (#EXTM3U, #EXTGRP, #EXTVLCOPT, etc.) aren't needed for playback.
                }
                else -> {
                    // Any non-comment, non-blank line is a stream URL.
                    channels += IptvChannel(
                        title = pendingTitle ?: line.substringAfterLast('/').ifBlank { "Channel ${channels.size + 1}" },
                        streamUrl = line,
                        logoUrl = pendingLogo,
                        groupTitle = pendingGroup
                    )
                    pendingTitle = null
                    pendingLogo = null
                    pendingGroup = null
                }
            }
        }
        return channels
    }
}
