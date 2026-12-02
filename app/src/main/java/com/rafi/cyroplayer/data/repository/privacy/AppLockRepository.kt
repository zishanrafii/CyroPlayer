package com.rafi.cyroplayer.data.repository.privacy

import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.local.AppLockSettingsEntity
import com.rafi.cyroplayer.data.local.PinHasher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class AppLockState(
    val enabled: Boolean = false,
    val hasPin: Boolean = false,
    val biometricEnabled: Boolean = false
)

/**
 * App-open gate: PIN required, with optional biometric (fingerprint/face) as a faster
 * alternative once a PIN exists. [isUnlockedThisSession] is checked by [AppLockGate] —
 * it resets to false on every process start, so the app always asks again after being
 * fully killed, matching how App Lock behaves in most Android apps.
 */
@Singleton
class AppLockRepository @Inject constructor(
    private val db: AppDatabase
) {
    private val _state = MutableStateFlow(AppLockState())
    val state: StateFlow<AppLockState> = _state.asStateFlow()

    private val _isUnlockedThisSession = MutableStateFlow(false)
    val isUnlockedThisSession: StateFlow<Boolean> = _isUnlockedThisSession.asStateFlow()

    suspend fun refresh() {
        val entity = db.appLockDao().get()
        _state.value = AppLockState(
            enabled = entity?.enabled ?: false,
            hasPin = entity?.pinHash != null,
            biometricEnabled = entity?.biometricEnabled ?: false
        )
    }

    /** Sets/replaces the PIN and turns App Lock on. */
    suspend fun setPin(pin: String) {
        val salt = PinHasher.newSalt()
        db.appLockDao().upsert(
            AppLockSettingsEntity(
                enabled = true,
                pinHash = PinHasher.hash(pin, salt),
                salt = salt,
                biometricEnabled = _state.value.biometricEnabled
            )
        )
        refresh()
    }

    suspend fun disable() {
        db.appLockDao().upsert(AppLockSettingsEntity(enabled = false, pinHash = null, salt = null, biometricEnabled = false))
        refresh()
        _isUnlockedThisSession.value = true // nothing to gate anymore
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        val current = db.appLockDao().get() ?: return
        db.appLockDao().upsert(current.copy(biometricEnabled = enabled))
        refresh()
    }

    suspend fun verifyPin(pin: String): Boolean {
        val entity = db.appLockDao().get() ?: return false
        val salt = entity.salt ?: return false
        val hash = entity.pinHash ?: return false
        val ok = PinHasher.matches(pin, salt, hash)
        if (ok) {
            if (PinHasher.needsUpgrade(hash)) {
                db.appLockDao().upsert(entity.copy(pinHash = PinHasher.hash(pin, salt)))
            }
            _isUnlockedThisSession.value = true
        }
        return ok
    }

    fun markUnlockedByBiometric() {
        _isUnlockedThisSession.value = true
    }
}
