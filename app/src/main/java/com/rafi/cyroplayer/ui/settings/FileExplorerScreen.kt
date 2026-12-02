package com.rafi.cyroplayer.ui.settings

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.repository.privacy.FolderLockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

sealed class ExplorerEntry {
    abstract val file: File
    data class Folder(override val file: File, val isLocked: Boolean, val isUnlocked: Boolean) : ExplorerEntry()
    data class MediaFile(override val file: File) : ExplorerEntry()
}

@HiltViewModel
class FileExplorerViewModel @Inject constructor(
    private val folderLockRepository: FolderLockRepository
) : ViewModel() {

    private val rootDir = Environment.getExternalStorageDirectory()

    private val _currentDir = MutableStateFlow(rootDir)
    val currentDir: StateFlow<File> = _currentDir.asStateFlow()

    private val _entries = MutableStateFlow<List<ExplorerEntry>>(emptyList())
    val entries: StateFlow<List<ExplorerEntry>> = _entries.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** Folder awaiting a PIN prompt before we navigate into it (set when the user taps a locked, not-yet-unlocked folder). */
    private val _pendingUnlock = MutableStateFlow<File?>(null)
    val pendingUnlock: StateFlow<File?> = _pendingUnlock.asStateFlow()

    private val _unlockError = MutableStateFlow<String?>(null)
    val unlockError: StateFlow<String?> = _unlockError.asStateFlow()

    /** Folder the user tapped the lock icon on, to configure/remove a lock. */
    private val _folderForLockSetup = MutableStateFlow<File?>(null)
    val folderForLockSetup: StateFlow<File?> = _folderForLockSetup.asStateFlow()

    init { loadDir(rootDir) }

    fun loadDir(dir: File) {
        viewModelScope.launch {
            _isLoading.value = true
            _currentDir.value = dir
            _entries.value = withContext(Dispatchers.IO) {
                val children = dir.listFiles()?.toList() ?: emptyList()
                val folders = children.filter { it.isDirectory && !it.isHidden }
                    .sortedBy { it.name.lowercase() }
                    .map {
                        ExplorerEntry.Folder(
                            it,
                            isLocked = folderLockRepository.isLocked(it.absolutePath),
                            isUnlocked = folderLockRepository.isUnlockedThisSession(it.absolutePath)
                        )
                    }
                val files = children.filter { it.isFile && isMediaFile(it) }
                    .sortedBy { it.name.lowercase() }
                    .map { ExplorerEntry.MediaFile(it) }
                folders + files
            }
            _isLoading.value = false
        }
    }

    private fun isMediaFile(file: File): Boolean {
        val ext = file.extension.lowercase()
        return ext in setOf("mp3", "flac", "wav", "m4a", "ogg", "aac", "mp4", "mkv", "webm", "avi", "3gp", "mov")
    }

    fun onFolderClick(folder: ExplorerEntry.Folder) {
        if (!folder.isLocked || folder.isUnlocked) {
            loadDir(folder.file)
        } else {
            _pendingUnlock.value = folder.file
        }
    }

    fun onUpClick(): Boolean {
        val parent = _currentDir.value.parentFile
        return if (parent != null && _currentDir.value != rootDir) {
            loadDir(parent)
            true
        } else false
    }

    fun submitUnlockPin(pin: String) {
        val target = _pendingUnlock.value ?: return
        viewModelScope.launch {
            val ok = folderLockRepository.tryUnlock(target.absolutePath, pin)
            if (ok) {
                _pendingUnlock.value = null
                _unlockError.value = null
                loadDir(target)
            } else {
                _unlockError.value = "Incorrect PIN. Try again."
            }
        }
    }

    fun cancelUnlock() {
        _pendingUnlock.value = null
        _unlockError.value = null
    }

    fun openLockSetup(folder: File) { _folderForLockSetup.value = folder }
    fun closeLockSetup() { _folderForLockSetup.value = null }

    private val _removeLockError = MutableStateFlow<String?>(null)
    val removeLockError: StateFlow<String?> = _removeLockError.asStateFlow()

    fun setLockPin(pin: String) {
        val target = _folderForLockSetup.value ?: return
        viewModelScope.launch {
            folderLockRepository.setLock(target.absolutePath, pin)
            _folderForLockSetup.value = null
            loadDir(_currentDir.value)
        }
    }

    fun removeLock(currentPin: String) {
        val target = _folderForLockSetup.value ?: return
        viewModelScope.launch {
            val ok = folderLockRepository.removeLock(target.absolutePath, currentPin)
            if (ok) {
                _folderForLockSetup.value = null
                _removeLockError.value = null
                loadDir(_currentDir.value)
            } else {
                _removeLockError.value = "Enter the correct PIN to remove the lock, or this folder is not locked."
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(
    onBack: () -> Unit,
    viewModel: FileExplorerViewModel = hiltViewModel()
) {
    val currentDir by viewModel.currentDir.collectAsState()
    val entries by viewModel.entries.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val pendingUnlock by viewModel.pendingUnlock.collectAsState()
    val unlockError by viewModel.unlockError.collectAsState()
    val folderForLockSetup by viewModel.folderForLockSetup.collectAsState()
    val removeLockError by viewModel.removeLockError.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(currentDir.name.ifEmpty { "Internal Storage" }, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = { if (!viewModel.onUpClick()) onBack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Go back")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            Text(
                "Tap a folder lock icon to protect it with a PIN. This hides the folder only inside the app; it does not encrypt the files.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                entries.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("This folder is empty.", textAlign = TextAlign.Center)
                }
                else -> LazyColumn {
                    items(entries, key = { it.file.absolutePath }) { entry ->
                        when (entry) {
                            is ExplorerEntry.Folder -> FolderRow(
                                entry = entry,
                                onClick = { viewModel.onFolderClick(entry) },
                                onLockClick = { viewModel.openLockSetup(entry.file) }
                            )
                            is ExplorerEntry.MediaFile -> ListItem(
                                leadingContent = {
                                    Icon(
                                        if (entry.file.extension.lowercase() in setOf("mp4", "mkv", "webm", "avi", "3gp", "mov"))
                                            Icons.Filled.VideoFile else Icons.Filled.AudioFile,
                                        contentDescription = null
                                    )
                                },
                                headlineContent = { Text(entry.file.name, maxLines = 1) },
                                supportingContent = { Text("${entry.file.length() / 1024} KB") }
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    pendingUnlock?.let { folder ->
        UnlockPinDialog(
            folderName = folder.name,
            error = unlockError,
            onDismiss = viewModel::cancelUnlock,
            onSubmit = viewModel::submitUnlockPin
        )
    }

    folderForLockSetup?.let { folder ->
        FolderLockSetupDialog(
            folderName = folder.name,
            removeError = removeLockError,
            onDismiss = viewModel::closeLockSetup,
            onSetLock = viewModel::setLockPin,
            onRemoveLock = viewModel::removeLock
        )
    }
}

@Composable
private fun FolderRow(entry: ExplorerEntry.Folder, onClick: () -> Unit, onLockClick: () -> Unit) {
    ListItem(
        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
        headlineContent = { Text(entry.file.name, maxLines = 1) },
        trailingContent = {
            IconButton(onClick = onLockClick) {
                Icon(
                    if (entry.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    contentDescription = if (entry.isLocked) "Locked folder" else "Set lock",
                    tint = if (entry.isLocked) MaterialTheme.colorScheme.primary else LocalContentColor.current
                )
            }
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun UnlockPinDialog(folderName: String, error: String?, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("\"$folderName\" is locked") },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("Enter PIN") },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                    ),
                    singleLine = true
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(pin) }, enabled = pin.isNotBlank()) { Text("Unlock") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun FolderLockSetupDialog(
    folderName: String,
    removeError: String?,
    onDismiss: () -> Unit,
    onSetLock: (String) -> Unit,
    onRemoveLock: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lock folder \"$folderName\"") },
        text = {
            Column {
                Text("Set a PIN for this folder, or enter the current PIN to remove its lock.")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("PIN") },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                    ),
                    singleLine = true
                )
                removeError?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSetLock(pin) }, enabled = pin.length >= 4) { Text("Set lock") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onRemoveLock(pin) }) { Text("Remove lock") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
