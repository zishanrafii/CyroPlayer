package com.rafi.cyroplayer.data.repository.privacy

import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.HiddenFolderEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Folders excluded from the Songs/Videos library scan. [hiddenPaths] is kept as a live
 * in-memory set (refreshed after every write) so [MediaRepository] can filter scan
 * results synchronously without an extra suspend hop per item.
 */
@Singleton
class HiddenFolderRepository @Inject constructor(
    private val db: AppDatabase
) {
    private val _hiddenPaths = MutableStateFlow<Set<String>>(emptySet())
    val hiddenPaths: StateFlow<Set<String>> = _hiddenPaths.asStateFlow()

    suspend fun refresh() {
        _hiddenPaths.value = db.hiddenFolderDao().getAll().map { it.path }.toSet()
    }

    suspend fun hideFolder(path: String) {
        db.hiddenFolderDao().insert(HiddenFolderEntity(path = path))
        refresh()
    }

    suspend fun unhideFolder(path: String) {
        db.hiddenFolderDao().delete(path)
        refresh()
    }

    suspend fun isHidden(path: String): Boolean = db.hiddenFolderDao().getAll().any { it.path == path }
}
