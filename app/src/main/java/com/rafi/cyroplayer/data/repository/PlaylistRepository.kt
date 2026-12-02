package com.rafi.cyroplayer.data.repository

import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.PlaylistEntity
import com.rafi.cyroplayer.data.local.PlaylistItemEntity
import com.rafi.cyroplayer.domain.model.MediaItem
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepository @Inject constructor(
    private val db: AppDatabase,
    private val mediaRepository: MediaRepository
) {
    suspend fun getAllPlaylists(): List<PlaylistEntity> = db.playlistDao().getAllPlaylists()

    suspend fun createPlaylist(name: String): Long =
        db.playlistDao().createPlaylist(PlaylistEntity(name = name))

    suspend fun addToPlaylist(playlistId: Long, mediaId: Long) {
        val position = db.playlistDao().getItemsForPlaylist(playlistId).size
        db.playlistDao().addItem(PlaylistItemEntity(playlistId, mediaId, position))
    }

    suspend fun removeFromPlaylist(playlistId: Long, mediaId: Long) {
        db.playlistDao().removeItem(playlistId, mediaId)
    }

    /** Resolves a playlist's stored media ids back into full MediaItems for display/playback. */
    suspend fun getPlaylistItems(playlistId: Long): List<MediaItem> {
        val ids = db.playlistDao().getItemsForPlaylist(playlistId)
            .sortedBy { it.position }
            .map { it.mediaId }
        return mediaRepository.resolveItems(ids)
    }
}
