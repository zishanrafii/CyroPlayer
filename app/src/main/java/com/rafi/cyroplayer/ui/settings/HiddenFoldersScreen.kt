package com.rafi.cyroplayer.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.repository.MediaRepository
import com.rafi.cyroplayer.data.repository.privacy.HiddenFolderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class LibraryFolder(val path: String, val itemCount: Int, val isHidden: Boolean)

@HiltViewModel
class HiddenFoldersViewModel @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val hiddenFolderRepository: HiddenFolderRepository
) : ViewModel() {

    private val _folders = MutableStateFlow<List<LibraryFolder>>(emptyList())
    val folders: StateFlow<List<LibraryFolder>> = _folders.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _isLoading.value = true
            val all = withContext(Dispatchers.IO) {
                mediaRepository.scanAudioRaw() + mediaRepository.scanVideoRaw()
            }
            val hidden = hiddenFolderRepository.hiddenPaths.value
            _folders.value = all
                .mapNotNull { it.filePath?.let { p -> File(p).parent } }
                .groupingBy { it }
                .eachCount()
                .map { (path, count) -> LibraryFolder(path, count, path in hidden) }
                .sortedBy { it.path }
            _isLoading.value = false
        }
    }

    fun toggleHidden(folder: LibraryFolder) {
        viewModelScope.launch {
            if (folder.isHidden) hiddenFolderRepository.unhideFolder(folder.path)
            else hiddenFolderRepository.hideFolder(folder.path)
            load()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenFoldersScreen(
    onBack: () -> Unit,
    viewModel: HiddenFoldersViewModel = hiltViewModel()
) {
    val folders by viewModel.folders.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hidden Folders") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Go back") }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            Text(
                "Folders switched off here are hidden from library scans. Their files are not deleted.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                folders.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No media folders found in your library.", textAlign = TextAlign.Center)
                }
                else -> LazyColumn {
                    items(folders, key = { it.path }) { folder ->
                        ListItem(
                            leadingContent = {
                                Icon(
                                    if (folder.isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Folder,
                                    contentDescription = null
                                )
                            },
                            headlineContent = { Text(folder.path, maxLines = 1) },
                            supportingContent = { Text("${folder.itemCount} files") },
                            trailingContent = {
                                Switch(
                                    checked = !folder.isHidden,
                                    onCheckedChange = { viewModel.toggleHidden(folder) }
                                )
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
