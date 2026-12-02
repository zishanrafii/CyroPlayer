package com.rafi.cyroplayer.data.repository

import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.MediaStatsEntity
import com.rafi.cyroplayer.data.repository.privacy.IncognitoController
import com.rafi.cyroplayer.domain.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks per-song/video favorite status, last-played time, and play count.
 * [favoriteIds] is a live-ish set (refreshed after any write) so UI hearts across the
 * app — library rows, Now Playing — can all reflect the same state without re-querying Room.
 *
 * While Incognito Mode is on ([IncognitoController]), [toggleFavorite] and [recordPlay]
 * are no-ops — nothing gets written to Play History, Most Played, or Favorites for the
 * rest of that session.
 */
@Singleton
class MediaStatsRepository @Inject constructor(
    private val db: AppDatabase,
    private val mediaRepository: MediaRepository,
    private val incognitoController: IncognitoController
) {
    private val _favoriteIds = MutableStateFlow<Set<Long>>(emptySet())
    val favoriteIds: StateFlow<Set<Long>> = _favoriteIds.asStateFlow()

    suspend fun refreshFavorites() {
        _favoriteIds.value = db.mediaStatsDao().getFavorites().map { it.mediaId }.toSet()
    }

    suspend fun isFavorite(mediaId: Long): Boolean =
        db.mediaStatsDao().getStats(mediaId)?.isFavorite ?: false

    suspend fun toggleFavorite(mediaId: Long) {
        if (incognitoController.isEnabled.value) return
        val dao = db.mediaStatsDao()
        val current = dao.getStats(mediaId) ?: MediaStatsEntity(mediaId = mediaId)
        dao.upsert(current.copy(isFavorite = !current.isFavorite))
        refreshFavorites()
    }

    /** Called whenever a track starts playing — bumps play count and last-played timestamp. */
    suspend fun recordPlay(mediaId: Long) {
        if (incognitoController.isEnabled.value) return
        val dao = db.mediaStatsDao()
        val current = dao.getStats(mediaId) ?: MediaStatsEntity(mediaId = mediaId)
        dao.upsert(
            current.copy(
                lastPlayedAt = System.currentTimeMillis(),
                playCount = current.playCount + 1
            )
        )
    }

    suspend fun favorites(): List<MediaItem> =
        mediaRepository.resolveItems(db.mediaStatsDao().getFavorites().map { it.mediaId })

    suspend fun recentlyPlayed(): List<MediaItem> =
        mediaRepository.resolveItems(db.mediaStatsDao().getRecentlyPlayed().map { it.mediaId })

    suspend fun mostPlayed(): List<MediaItem> =
        mediaRepository.resolveItems(db.mediaStatsDao().getMostPlayed().map { it.mediaId })
}
