package com.rafi.cyroplayer.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.local.CustomizationSettings
import com.rafi.cyroplayer.data.local.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Root-level theme state, collected once in MainActivity and passed down into
 * MediaPlayerTheme. Kept separate from SettingsViewModel/ThemeSettingsViewModel (which
 * also read UserPreferencesRepository) since this one lives above AppNavHost and must
 * never be recreated when the user navigates between screens.
 */
@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val prefsRepository: UserPreferencesRepository
) : ViewModel() {
    val settings: StateFlow<CustomizationSettings> = prefsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CustomizationSettings()
    )
}
