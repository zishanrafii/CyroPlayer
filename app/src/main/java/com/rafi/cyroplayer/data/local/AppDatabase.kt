package com.rafi.cyroplayer.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String
)

@Entity(tableName = "playlist_items", primaryKeys = ["playlistId", "mediaId"])
data class PlaylistItemEntity(
    val playlistId: Long,
    val mediaId: Long,
    val position: Int
)

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Insert
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position")
    suspend fun getItemsForPlaylist(playlistId: Long): List<PlaylistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeItem(playlistId: Long, mediaId: Long)

    @Query("SELECT DISTINCT mediaId FROM playlist_items")
    suspend fun getAllReferencedMediaIds(): List<Long>

    @Query("DELETE FROM playlist_items WHERE mediaId = :mediaId")
    suspend fun removeItemEverywhere(mediaId: Long)
}

/**
 * Per-song/video stats: whether it's favorited, when it was last played, and how many
 * times it's been played. One row per media id, created lazily on first interaction.
 */
@Entity(tableName = "media_stats")
data class MediaStatsEntity(
    @PrimaryKey val mediaId: Long,
    val isFavorite: Boolean = false,
    val lastPlayedAt: Long = 0L,
    val playCount: Int = 0
)

@Dao
interface MediaStatsDao {
    @Query("SELECT * FROM media_stats WHERE mediaId = :mediaId")
    suspend fun getStats(mediaId: Long): MediaStatsEntity?

    @Query("SELECT * FROM media_stats WHERE isFavorite = 1")
    suspend fun getFavorites(): List<MediaStatsEntity>

    @Query("SELECT * FROM media_stats WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 100")
    suspend fun getRecentlyPlayed(): List<MediaStatsEntity>

    @Query("SELECT * FROM media_stats WHERE playCount > 0 ORDER BY playCount DESC LIMIT 100")
    suspend fun getMostPlayed(): List<MediaStatsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MediaStatsEntity)

    @Query("SELECT mediaId FROM media_stats")
    suspend fun getAllReferencedMediaIds(): List<Long>

    @Query("DELETE FROM media_stats WHERE mediaId = :mediaId")
    suspend fun delete(mediaId: Long)
}

/**
 * A remembered network source the user has opened before — a direct URL, an IPTV
 * playlist, a WebDAV/FTP/SMB path — so "Recent URLs" can offer one-tap reopening.
 */
@Entity(tableName = "network_history")
data class NetworkHistoryEntity(
    @PrimaryKey val url: String,
    val title: String,
    val kind: String, // matches NetworkSourceKind.name
    val lastOpenedAt: Long,
    @ColumnInfo(defaultValue = "0") val requiresAuthentication: Boolean = false
)

@Dao
interface NetworkHistoryDao {
    @Query("SELECT * FROM network_history ORDER BY lastOpenedAt DESC LIMIT 50")
    suspend fun getRecent(): List<NetworkHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NetworkHistoryEntity)

    @Query("DELETE FROM network_history WHERE url = :url")
    suspend fun delete(url: String)

    @Query("DELETE FROM network_history")
    suspend fun clear()
}

/**
 * A user-created marker at a specific position inside one media item — e.g. "intro ends"
 * or "resume lecture here" — distinct from the automatic "last played position" tracking
 * in [MediaStatsEntity]. A single track can have many bookmarks.
 */
@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaId: Long,
    val positionMs: Long,
    val label: String,
    val createdAt: Long
)

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE mediaId = :mediaId ORDER BY positionMs")
    suspend fun getForMedia(mediaId: Long): List<BookmarkEntity>

    @Insert
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM bookmarks WHERE mediaId = :mediaId")
    suspend fun deleteAllForMedia(mediaId: Long)
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            "ALTER TABLE network_history ADD COLUMN requiresAuthentication INTEGER NOT NULL DEFAULT 0"
        )
    }
}

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        MediaStatsEntity::class,
        NetworkHistoryEntity::class,
        // Phase 4 — Library & Privacy
        HiddenFolderEntity::class,
        FolderLockEntity::class,
        AppLockSettingsEntity::class,
        // Phase 6 — Bookmarks
        BookmarkEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun mediaStatsDao(): MediaStatsDao
    abstract fun networkHistoryDao(): NetworkHistoryDao
    abstract fun hiddenFolderDao(): HiddenFolderDao
    abstract fun folderLockDao(): FolderLockDao
    abstract fun appLockDao(): AppLockDao
    abstract fun bookmarkDao(): BookmarkDao
}
