package com.rafi.cyroplayer.data.local

import androidx.room.*

/**
 * A folder path excluded from the Songs/Videos scan (Hidden/Private Folder).
 * Storing the folder path only — matching is prefix-based against each media
 * item's parent directory, so hiding a folder also hides its subfolders.
 */
@Entity(tableName = "hidden_folders")
data class HiddenFolderEntity(
    @PrimaryKey val path: String,
    val hiddenAt: Long = System.currentTimeMillis()
)

@Dao
interface HiddenFolderDao {
    @Query("SELECT * FROM hidden_folders ORDER BY hiddenAt DESC")
    suspend fun getAll(): List<HiddenFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: HiddenFolderEntity)

    @Query("DELETE FROM hidden_folders WHERE path = :path")
    suspend fun delete(path: String)
}

/**
 * A folder locked with its own PIN (UI-level gate only — files are not encrypted).
 * [pinHash]/[salt] follow the same salted-SHA-256 scheme as [AppLockSettingsEntity].
 */
@Entity(tableName = "folder_locks")
data class FolderLockEntity(
    @PrimaryKey val path: String,
    val pinHash: String,
    val salt: String,
    val lockedAt: Long = System.currentTimeMillis()
)

@Dao
interface FolderLockDao {
    @Query("SELECT * FROM folder_locks ORDER BY lockedAt DESC")
    suspend fun getAll(): List<FolderLockEntity>

    @Query("SELECT * FROM folder_locks WHERE path = :path")
    suspend fun get(path: String): FolderLockEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FolderLockEntity)

    @Query("DELETE FROM folder_locks WHERE path = :path")
    suspend fun delete(path: String)
}

/**
 * Single-row app-wide lock settings: PIN (salted-hash, never plaintext) plus whether
 * biometric unlock is additionally allowed. [id] is always 0 — this is a settings
 * singleton, not a real collection, following the same single-row pattern Room needs
 * an explicit (if unused) primary key for.
 */
@Entity(tableName = "app_lock_settings")
data class AppLockSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val enabled: Boolean = false,
    val pinHash: String? = null,
    val salt: String? = null,
    val biometricEnabled: Boolean = false
)

@Dao
interface AppLockDao {
    @Query("SELECT * FROM app_lock_settings WHERE id = 0")
    suspend fun get(): AppLockSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppLockSettingsEntity)
}
