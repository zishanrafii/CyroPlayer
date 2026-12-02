package com.rafi.cyroplayer.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.backup.BackupManager
import com.rafi.cyroplayer.data.backup.BackupResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupManager: BackupManager
) : ViewModel() {
    var lastResult by mutableStateOf<BackupResult?>(null)
        private set
    var isBusy by mutableStateOf(false)
        private set

    fun suggestedFileName() = backupManager.suggestedFileName()

    fun export(uri: android.net.Uri) {
        isBusy = true
        viewModelScope.launch {
            lastResult = backupManager.exportTo(uri)
            isBusy = false
        }
    }

    fun import(uri: android.net.Uri) {
        isBusy = true
        viewModelScope.launch {
            lastResult = backupManager.importFrom(uri)
            isBusy = false
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = hiltViewModel()
) {
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.export(it) } }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.import(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Save your playlists and app settings to a JSON file. You can restore them later or move them to another device.",
                style = MaterialTheme.typography.bodyMedium
            )

            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Not included", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "• Security PINs are not included. Set them up again on each device.\n" +
                            "• Music and video files are not copied; only app data is backed up.\n" +
                            "• Some playlist items may not be found after moving to another device.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Button(
                onClick = { exportLauncher.launch(viewModel.suggestedFileName()) },
                enabled = !viewModel.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Export backup (.json)")
            }

            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json")) },
                enabled = !viewModel.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Import backup")
            }

            if (viewModel.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            viewModel.lastResult?.let { result ->
                val (message, isError) = when (result) {
                    is BackupResult.Success -> "Completed — ${result.summary}" to false
                    is BackupResult.Failure -> "Failed: ${result.message}" to true
                }
                Text(
                    message,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Text(
                "Network passwords are removed from backup files for your security.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
