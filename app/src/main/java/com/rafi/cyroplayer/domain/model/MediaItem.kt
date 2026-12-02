package com.rafi.cyroplayer.domain.model

enum class MediaType { AUDIO, VIDEO }

data class MediaItem(
    val id: Long,
    val title: String,
    val artist: String?,
    val albumArtUri: String?,
    val durationMs: Long,
    val contentUri: String,
    val type: MediaType,
    // Absolute on-disk path (MediaStore.MediaColumns.DATA) and file size — needed for
    // Phase 4's library-management tools (hidden folders, duplicate finder, missing-file
    // cleaner, file explorer). Defaulted so existing call sites building a MediaItem
    // without these (e.g. network/IPTV mapping) keep compiling.
    val filePath: String? = null,
    val sizeBytes: Long = 0L
)

data class Playlist(
    val id: Long,
    val name: String,
    val itemIds: List<Long>
)

/**
 * A folder on disk grouping one or more videos — used by the Library screen's Xplayer-style
 * "folder list first, drill into videos" layout for the Videos tab.
 *
 * [thumbnailUri] is just the content URI of one video inside the folder (same URI scanVideo()
 * already produces for row thumbnails) — it is NOT a pre-rendered bitmap. The actual frame is
 * decoded lazily and off the main thread by Coil's VideoFrameDecoder (already registered in
 * CyroPlayerApp) only when the folder row is actually composed on screen, and Coil caches the
 * result — so building this list never touches MediaMetadataRetriever directly.
 */
data class VideoFolder(
    val path: String,
    val name: String,
    val videoCount: Int,
    val thumbnailUri: String?
)
