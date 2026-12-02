package com.rafi.cyroplayer.data.repository

import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.NetworkHistoryEntity
import com.rafi.cyroplayer.domain.model.NetworkSourceKind
import com.rafi.cyroplayer.data.network.NetworkUriUtils
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NetworkHistoryRepository @Inject constructor(
    private val db: AppDatabase
) {
    private val _recent = MutableStateFlow<List<NetworkHistoryEntity>>(emptyList())
    val recent: StateFlow<List<NetworkHistoryEntity>> = _recent.asStateFlow()

    suspend fun refresh() {
        val stored = db.networkHistoryDao().getRecent()
        val safeEntries = stored.map { entry ->
            val hadCredentials = runCatching { !Uri.parse(entry.url).userInfo.isNullOrEmpty() }.getOrDefault(false)
            val safeUrl = NetworkUriUtils.sanitizeForHistory(entry.url)
            val safeEntry = entry.copy(
                url = safeUrl,
                requiresAuthentication = entry.requiresAuthentication || hadCredentials
            )
            if (safeEntry != entry) {
                db.networkHistoryDao().delete(entry.url)
                db.networkHistoryDao().upsert(safeEntry)
            }
            safeEntry
        }
        _recent.value = safeEntries
    }

    suspend fun record(url: String, title: String, kind: NetworkSourceKind) {
        val safeUrl = NetworkUriUtils.sanitizeForHistory(url)
        db.networkHistoryDao().upsert(
            NetworkHistoryEntity(
                url = safeUrl,
                title = title,
                kind = kind.name,
                lastOpenedAt = System.currentTimeMillis(),
                requiresAuthentication = runCatching { !Uri.parse(url).userInfo.isNullOrEmpty() }.getOrDefault(false)
            )
        )
        refresh()
    }

    suspend fun remove(url: String) {
        db.networkHistoryDao().delete(NetworkUriUtils.sanitizeForHistory(url))
        refresh()
    }

    suspend fun clear() {
        db.networkHistoryDao().clear()
        refresh()
    }
}
