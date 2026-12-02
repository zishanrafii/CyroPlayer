package com.rafi.cyroplayer.data.repository.privacy

import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.FolderLockEntity
import com.rafi.cyroplayer.data.local.PinHasher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI-level PIN lock per folder. Locking a folder doesn't encrypt its files — it just
 * requires a correct PIN before [FileExplorerScreen]/[HiddenFoldersScreen] reveal its
 * contents in this app. [unlockedThisSession] resets on process death by design, so a
 * locked folder always re-prompts on a fresh app launch.
 */
@Singleton
class FolderLockRepository @Inject constructor(
    private val db: AppDatabase
) {
    private val _lockedPaths = MutableStateFlow<Set<String>>(emptySet())
    val lockedPaths: StateFlow<Set<String>> = _lockedPaths.asStateFlow()

    private val _unlockedThisSession = MutableStateFlow<Set<String>>(emptySet())
    val unlockedThisSession: StateFlow<Set<String>> = _unlockedThisSession.asStateFlow()

    suspend fun refresh() {
        _lockedPaths.value = db.folderLockDao().getAll().map { it.path }.toSet()
    }

    fun isLocked(path: String): Boolean = path in _lockedPaths.value

    fun isUnlockedThisSession(path: String): Boolean = path in _unlockedThisSession.value

    suspend fun setLock(path: String, pin: String) {
        val salt = PinHasher.newSalt()
        db.folderLockDao().upsert(
            FolderLockEntity(path = path, pinHash = PinHasher.hash(pin, salt), salt = salt)
        )
        refresh()
    }

    suspend fun removeLock(path: String, currentPin: String): Boolean {
        val entity = db.folderLockDao().get(path) ?: return false
        if (!PinHasher.matches(currentPin, entity.salt, entity.pinHash)) return false
        db.folderLockDao().delete(path)
        _unlockedThisSession.value -= path
        refresh()
        return true
    }

    /** Checks [pin] against the stored hash and, if correct, marks the folder unlocked for this session. */
    suspend fun tryUnlock(path: String, pin: String): Boolean {
        val entity = db.folderLockDao().get(path) ?: return false
        val ok = PinHasher.matches(pin, entity.salt, entity.pinHash)
        if (ok) {
            if (PinHasher.needsUpgrade(entity.pinHash)) {
                db.folderLockDao().upsert(entity.copy(pinHash = PinHasher.hash(pin, entity.salt)))
            }
            _unlockedThisSession.value += path
        }
        return ok
    }
}
