package com.rafi.cyroplayer.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.rafi.cyroplayer.data.repository.privacy.HiddenFolderRepository
import com.rafi.cyroplayer.domain.model.MediaItem
import com.rafi.cyroplayer.domain.model.MediaType
import com.rafi.cyroplayer.domain.model.VideoFolder
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaRepository @Inject constructor(
    private val context: Context,
    private val hiddenFolderRepository: HiddenFolderRepository
) {
    // Cached after each raw scan so playlist lookups (by id) and library-management tools
    // (duplicate finder, missing-file cleaner) don't need to re-query MediaStore.
    // These caches are UNFILTERED — hidden-folder filtering happens on top, in scanAudio/scanVideo.
    private var cachedAudioRaw: List<MediaItem> = emptyList()
    private var cachedVideoRaw: List<MediaItem> = emptyList()

    /** Songs tab — respects Hidden/Private Folder exclusions. */
    fun scanAudio(): List<MediaItem> = scanAudioRaw().filterNot { isInHiddenFolder(it.filePath) }

    /** Videos tab — respects Hidden/Private Folder exclusions. */
    fun scanVideo(): List<MediaItem> = scanVideoRaw().filterNot { isInHiddenFolder(it.filePath) }

    /** Unfiltered scan, including hidden folders — for library-management tools that need full visibility. */
    fun scanAudioRaw(): List<MediaItem> = scan(
        collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        type = MediaType.AUDIO
    ).also { cachedAudioRaw = it }

    fun scanVideoRaw(): List<MediaItem> = scan(
        collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        type = MediaType.VIDEO
    ).also { cachedVideoRaw = it }

    /** Resolves ids against the last scan's results — used by playlists to rebuild queues. */
    fun resolveItems(ids: List<Long>): List<MediaItem> {
        val all = (cachedAudioRaw + cachedVideoRaw).associateBy { it.id }
        return ids.mapNotNull { all[it] }
    }

    /** All known media, unfiltered — used by Duplicate Finder / Missing File Cleaner / File Explorer indexing. */
    fun allMediaRaw(): List<MediaItem> = cachedAudioRaw + cachedVideoRaw

    /**
     * Groups an already-scanned video list (e.g. from [scanVideo]) into per-folder buckets for
     * the Library screen's folder-list view.
     *
     * IMPORTANT: this is pure, in-memory grouping over data the scan already produced — it never
     * calls MediaMetadataRetriever and never touches disk/MediaStore itself, so it's cheap enough
     * to call from the main thread. [VideoFolder.thumbnailUri] is just the content URI of one
     * video in the folder (same value [MediaItem.albumArtUri] already carries for videos); the
     * actual frame is decoded lazily, off the main thread, and cached by Coil's VideoFrameDecoder
     * only when a folder row actually scrolls into view — not while building this list.
     */
    fun groupVideosByFolder(videos: List<MediaItem>): List<VideoFolder> = videos
        .mapNotNull { item -> item.filePath?.let { File(it).parent }?.let { parent -> parent to item } }
        .groupBy({ it.first }, { it.second })
        .map { (path, items) ->
            VideoFolder(
                path = path,
                name = File(path).name,
                videoCount = items.size,
                thumbnailUri = items.first().albumArtUri
            )
        }
        .sortedBy { it.name.lowercase() }

    private fun isInHiddenFolder(path: String?): Boolean {
        if (path == null) return false
        val parent = File(path).parent ?: return false
        val hidden = hiddenFolderRepository.hiddenPaths.value
        return hidden.any { hiddenPath -> parent == hiddenPath || parent.startsWith("$hiddenPath/") }
    }

    private fun scan(collection: Uri, type: MediaType): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val baseProjection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.TITLE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.SIZE
        )
        // ARTIST and ALBUM_ID only exist in the audio table — requesting them against the
        // video collection makes ContentResolver.query() throw IllegalArgumentException.
        val projection = when (type) {
            MediaType.AUDIO -> baseProjection + arrayOf(
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM_ID
            )
            MediaType.VIDEO -> baseProjection
        }
        context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.TITLE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)

                val artUri = when (type) {
                    MediaType.AUDIO -> {
                        // Legacy per-album artwork URI — works across API levels without extra I/O.
                        if (albumIdCol >= 0) {
                            val albumId = cursor.getLong(albumIdCol)
                            ContentUris.withAppendedId(
                                Uri.parse("content://media/external/audio/albumart"), albumId
                            ).toString()
                        } else null
                    }
                    // For video, Coil (with coil-video's VideoFrameDecoder registered in
                    // MediaPlayerApp) can decode a real frame straight from the content uri.
                    MediaType.VIDEO -> uri.toString()
                }

                items += MediaItem(
                    id = id,
                    title = cursor.getString(titleCol) ?: "Unknown",
                    artist = if (artistCol >= 0) cursor.getString(artistCol) else null,
                    albumArtUri = artUri,
                    durationMs = cursor.getLong(durationCol),
                    contentUri = uri.toString(),
                    type = type,
                    filePath = if (dataCol >= 0) cursor.getString(dataCol) else null,
                    sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                )
            }
        }
        return items
    }
}
