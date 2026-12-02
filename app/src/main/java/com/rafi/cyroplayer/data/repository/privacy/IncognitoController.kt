package com.rafi.cyroplayer.data.repository.privacy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Incognito Mode — deliberately session-only, in-memory state (never persisted to Room).
 * While on, [MediaStatsRepository] skips writes to Play History/Most Played and Favorites.
 * Always resets to off on a fresh process start, matching "off by default" expectations
 * for a privacy toggle — nobody wants incognito silently still on from last week.
 */
@Singleton
class IncognitoController @Inject constructor() {
    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
    }
}
