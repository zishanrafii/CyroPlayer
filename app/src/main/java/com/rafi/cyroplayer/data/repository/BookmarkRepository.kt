package com.rafi.cyroplayer.data.repository

import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.BookmarkEntity
import javax.inject.Inject
import javax.inject.Singleton

/** A bookmark the way the UI wants it — already sorted, with a display-ready id. */
data class Bookmark(
    val id: Long,
    val mediaId: Long,
    val positionMs: Long,
    val label: String,
    val createdAt: Long
)

private fun BookmarkEntity.toBookmark() = Bookmark(id, mediaId, positionMs, label, createdAt)

/**
 * Named position markers inside a single track/video — e.g. "recap starts", "resume from
 * here" — separate from [MediaStatsRepository]'s automatic last-played tracking. A track
 * can have any number of bookmarks; the player screen lists them for the currently open item.
 */
@Singleton
class BookmarkRepository @Inject constructor(
    private val db: AppDatabase
) {
    suspend fun getForMedia(mediaId: Long): List<Bookmark> =
        db.bookmarkDao().getForMedia(mediaId).map { it.toBookmark() }

    /** [label] defaults to the position itself (e.g. "12:34") when the user doesn't name it. */
    suspend fun add(mediaId: Long, positionMs: Long, label: String) {
        db.bookmarkDao().insert(
            BookmarkEntity(
                mediaId = mediaId,
                positionMs = positionMs,
                label = label,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun delete(id: Long) = db.bookmarkDao().delete(id)

    suspend fun deleteAllForMedia(mediaId: Long) = db.bookmarkDao().deleteAllForMedia(mediaId)
}
