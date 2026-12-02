package com.rafi.cyroplayer.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.rafi.cyroplayer.data.repository.privacy.IncognitoController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val incognitoController: IncognitoController
) : ViewModel() {
    val incognitoEnabled = incognitoController.isEnabled
    fun setIncognito(enabled: Boolean) = incognitoController.setEnabled(enabled)
}

@Composable
fun SettingsScreen(
    onOpenHiddenFolders: () -> Unit,
    onOpenDuplicateFinder: () -> Unit,
    onOpenMissingFileCleaner: () -> Unit,
    onOpenFileExplorer: () -> Unit,
    onOpenAppLock: () -> Unit,
    onOpenThemeSettings: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenScreenRecorder: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val incognito by viewModel.incognitoEnabled.collectAsState()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)
    ) {
        Text(
            "Settings",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
        )

        SettingsSection("PERSONALIZATION")
        SettingsRow(Icons.Filled.Palette, "Appearance", "Theme, colors, fonts, and app icons", onOpenThemeSettings)

        SettingsSection("LIBRARY")
        SettingsRow(Icons.Filled.FolderOff, "Hidden folders", "Hide folders from your library", onOpenHiddenFolders)
        SettingsRow(Icons.Filled.ContentCopy, "Duplicate finder", "Find duplicate songs and videos", onOpenDuplicateFinder)
        SettingsRow(Icons.Filled.CleaningServices, "Missing files", "Remove entries for files no longer on your device", onOpenMissingFileCleaner)
        SettingsRow(Icons.Filled.Folder, "File explorer", "Browse folders and manage folder locks", onOpenFileExplorer)

        SettingsSection("PRIVACY & SECURITY")
        ListItem(
            leadingContent = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
            headlineContent = { Text("Incognito mode") },
            supportingContent = { Text("Do not save this session to Play History or Favorites") },
            trailingContent = { Switch(checked = incognito, onCheckedChange = viewModel::setIncognito) }
        )
        HorizontalDivider()
        SettingsRow(Icons.Filled.Fingerprint, "App lock", "Protect the app with a PIN or biometrics", onOpenAppLock)

        SettingsSection("TOOLS & BACKUP")
        SettingsRow(Icons.Filled.Backup, "Backup & restore", "Export or restore app settings and playlists", onOpenBackup)
        SettingsRow(Icons.Filled.FiberManualRecord, "Screen recorder", "Record your screen and save it to your gallery", onOpenScreenRecorder)
    }
}

@Composable
private fun SettingsSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick)
    )
    HorizontalDivider()
}
