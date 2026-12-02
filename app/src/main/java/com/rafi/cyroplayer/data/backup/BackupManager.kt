package com.rafi.cyroplayer.data.backup

import androidx.room.withTransaction

import android.content.Context
import android.net.Uri
import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.AppTheme
import com.rafi.cyroplayer.data.local.FontChoice
import com.rafi.cyroplayer.data.local.HiddenFolderEntity
import com.rafi.cyroplayer.data.local.IconPack
import com.rafi.cyroplayer.data.local.MediaStatsEntity
import com.rafi.cyroplayer.data.local.NetworkHistoryEntity
import com.rafi.cyroplayer.data.local.PlaylistEntity
import com.rafi.cyroplayer.data.local.PlaylistItemEntity
import com.rafi.cyroplayer.data.local.UserPreferencesRepository
import com.rafi.cyroplayer.data.network.NetworkUriUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private const val BACKUP_VERSION = 1

sealed class BackupResult {
    data class Success(val summary: String) : BackupResult()
    data class Failure(val message: String) : BackupResult()
}

/**
 * Local JSON export/import of everything that's reasonable to move between installs:
 * playlists, favorites/play-history, network (IPTV/URL) history, hidden-folder rules,
 * and theme/customization preferences.
 *
 * Deliberately EXCLUDED, on purpose:
 * - Folder Lock and App Lock PIN hashes/salts — restoring a security credential from a
 *   JSON file defeats the point of it being device-local, and a hash without its exact
 *   original salt handling context is not something we want floating around in a plain
 *   export file the user might casually share.
 * - The actual media files themselves — this is a metadata/settings backup, not a
 *   file-content backup.
 *
 * Known limitation: playlists and favorites reference Android MediaStore media ids,
 * which are local to a specific device's media database, not the file's identity. If a
 * backup is imported on a different phone (or after a factory reset that re-scans
 * storage), MediaStore may assign the same files different ids, so some playlist/favorite
 * entries can fail to resolve. This is a limitation of relying on MediaStore ids rather
 * than something Backup itself can fully work around — see the "Cloud Sync" notes in
 * README.md for what a more robust (path+hash based) scheme would need.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val prefsRepository: UserPreferencesRepository
) {
    suspend fun exportTo(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        runCatching {
            val json = buildBackupJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toString(2).toByteArray())
            } ?: return@runCatching BackupResult.Failure("Could not write the backup file.")
            BackupResult.Success(summarize(json))
        }.getOrElse { BackupResult.Failure(it.message ?: "Backup failed.") }
    }

    suspend fun importFrom(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: return@runCatching BackupResult.Failure("Could not read the backup file.")
            val json = JSONObject(text)
            if (json.optInt("backupVersion", -1) !in 1..BACKUP_VERSION) {
                return@runCatching BackupResult.Failure("This backup file is not supported.")
            }
            restoreFromJson(json)
            BackupResult.Success(summarize(json))
        }.getOrElse { BackupResult.Failure(it.message ?: "Import failed.") }
    }

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        return "CyroPlayer_Backup_$stamp.json"
    }

    // ---- Export ----

    private suspend fun buildBackupJson(): JSONObject {
        val root = JSONObject()
        root.put("backupVersion", BACKUP_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val playlistsArray = JSONArray()
        db.playlistDao().getAllPlaylists().forEach { playlist ->
            val items = db.playlistDao().getItemsForPlaylist(playlist.id)
            val itemsArray = JSONArray()
            items.forEach { item ->
                itemsArray.put(JSONObject().apply {
                    put("mediaId", item.mediaId)
                    put("position", item.position)
                })
            }
            playlistsArray.put(JSONObject().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("items", itemsArray)
            })
        }
        root.put("playlists", playlistsArray)

        val statsArray = JSONArray()
        (db.mediaStatsDao().getFavorites() + db.mediaStatsDao().getRecentlyPlayed() + db.mediaStatsDao().getMostPlayed())
            .distinctBy { it.mediaId }
            .forEach { stat ->
                statsArray.put(JSONObject().apply {
                    put("mediaId", stat.mediaId)
                    put("isFavorite", stat.isFavorite)
                    put("lastPlayedAt", stat.lastPlayedAt)
                    put("playCount", stat.playCount)
                })
            }
        root.put("mediaStats", statsArray)

        val networkArray = JSONArray()
        db.networkHistoryDao().getRecent().forEach { entry ->
            networkArray.put(JSONObject().apply {
                put("url", NetworkUriUtils.sanitizeForHistory(entry.url))
                put("title", entry.title)
                put("kind", entry.kind)
                put("lastOpenedAt", entry.lastOpenedAt)
                put("requiresAuthentication", entry.requiresAuthentication)
            })
        }
        root.put("networkHistory", networkArray)

        val hiddenArray = JSONArray()
        db.hiddenFolderDao().getAll().forEach { folder ->
            hiddenArray.put(JSONObject().apply {
                put("path", folder.path)
                put("hiddenAt", folder.hiddenAt)
            })
        }
        root.put("hiddenFolders", hiddenArray)

        val prefs = prefsRepository.settings.first()
        root.put("preferences", JSONObject().apply {
            put("theme", prefs.theme.name)
            prefs.customAccentArgb?.let { put("customAccentArgb", it) }
            put("fontChoice", prefs.fontChoice.name)
            put("iconPack", prefs.iconPack.name)
            put("notificationShowFavorite", prefs.notificationShowFavorite)
            put("screenshotAsJpeg", prefs.screenshotAsJpeg)
        })

        return root
    }

    // ---- Import ----

    private suspend fun restoreFromJson(json: JSONObject) {
        // Keep database restoration atomic: malformed or interrupted imports must not
        // leave half-created playlists or partially restored metadata.
        db.withTransaction {
            json.optJSONArray("playlists")?.let { playlists ->
            for (i in 0 until playlists.length()) {
                val playlistJson = playlists.getJSONObject(i)
                val newId = db.playlistDao().createPlaylist(PlaylistEntity(name = playlistJson.getString("name")))
                val items = playlistJson.optJSONArray("items") ?: JSONArray()
                for (j in 0 until items.length()) {
                    val itemJson = items.getJSONObject(j)
                    db.playlistDao().addItem(
                        PlaylistItemEntity(
                            playlistId = newId,
                            mediaId = itemJson.getLong("mediaId"),
                            position = itemJson.optInt("position", j)
                        )
                    )
                }
            }
        }

        json.optJSONArray("mediaStats")?.let { stats ->
            for (i in 0 until stats.length()) {
                val statJson = stats.getJSONObject(i)
                db.mediaStatsDao().upsert(
                    MediaStatsEntity(
                        mediaId = statJson.getLong("mediaId"),
                        isFavorite = statJson.optBoolean("isFavorite", false),
                        lastPlayedAt = statJson.optLong("lastPlayedAt", 0L),
                        playCount = statJson.optInt("playCount", 0)
                    )
                )
            }
        }

        json.optJSONArray("networkHistory")?.let { history ->
            for (i in 0 until history.length()) {
                val entryJson = history.getJSONObject(i)
                db.networkHistoryDao().upsert(
                    NetworkHistoryEntity(
                        url = NetworkUriUtils.sanitizeForHistory(entryJson.getString("url")),
                        title = entryJson.optString("title", ""),
                        kind = entryJson.optString("kind", "DIRECT_URL"),
                        lastOpenedAt = entryJson.optLong("lastOpenedAt", System.currentTimeMillis()),
                        requiresAuthentication = entryJson.optBoolean("requiresAuthentication", false)
                    )
                )
            }
        }

        json.optJSONArray("hiddenFolders")?.let { folders ->
            for (i in 0 until folders.length()) {
                val folderJson = folders.getJSONObject(i)
                db.hiddenFolderDao().insert(
                    HiddenFolderEntity(
                        path = folderJson.getString("path"),
                        hiddenAt = folderJson.optLong("hiddenAt", System.currentTimeMillis())
                    )
                )
            }
        }

        }

        // Preferences live in DataStore rather than Room, so restore them after the
        // database transaction has committed successfully.
        json.optJSONObject("preferences")?.let { prefs ->
            prefs.optString("theme", null)?.let { name ->
                runCatching { AppTheme.valueOf(name) }.getOrNull()?.let { prefsRepository.setTheme(it) }
            }
            if (prefs.has("customAccentArgb")) {
                prefsRepository.setCustomAccent(prefs.optLong("customAccentArgb"))
            }
            prefs.optString("fontChoice", null)?.let { name ->
                runCatching { FontChoice.valueOf(name) }.getOrNull()?.let { prefsRepository.setFontChoice(it) }
            }
            prefs.optString("iconPack", null)?.let { name ->
                runCatching { IconPack.valueOf(name) }.getOrNull()?.let { prefsRepository.setIconPack(it) }
            }
            if (prefs.has("notificationShowFavorite")) {
                prefsRepository.setNotificationShowFavorite(prefs.optBoolean("notificationShowFavorite", true))
            }
            if (prefs.has("screenshotAsJpeg")) {
                prefsRepository.setScreenshotAsJpeg(prefs.optBoolean("screenshotAsJpeg", false))
            }
        }
    }

    private fun summarize(json: JSONObject): String {
        val playlists = json.optJSONArray("playlists")?.length() ?: 0
        val stats = json.optJSONArray("mediaStats")?.length() ?: 0
        val history = json.optJSONArray("networkHistory")?.length() ?: 0
        return "Playlists: $playlists, media records: $stats, network history items: $history"
    }
}
