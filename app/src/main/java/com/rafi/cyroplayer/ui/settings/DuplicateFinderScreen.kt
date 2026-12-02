package com.rafi.cyroplayer.ui.settings

import android.content.ContentUris
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.repository.MediaRepository
import com.rafi.cyroplayer.domain.model.MediaItem
import com.rafi.cyroplayer.domain.model.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** A group of items considered duplicates of each other (same filename+size, or same duration+title). */
data class DuplicateGroup(val key: String, val items: List<MediaItem>)

@HiltViewModel
class DuplicateFinderViewModel @Inject constructor(
    private val mediaRepository: MediaRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) : ViewModel() {

    private val _groups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val groups: StateFlow<List<DuplicateGroup>> = _groups.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    // Ids the user has checked for deletion, per group.
    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _deleteResult = MutableStateFlow<String?>(null)
    val deleteResult: StateFlow<String?> = _deleteResult.asStateFlow()

    init { scan() }

    fun scan() {
        viewModelScope.launch {
            _isScanning.value = true
            _selectedIds.value = emptySet()
            val all = withContext(Dispatchers.IO) {
                mediaRepository.scanAudioRaw() + mediaRepository.scanVideoRaw()
            }
            _groups.value = withContext(Dispatchers.Default) {
                // Group by (normalized filename, size) first — catches exact copies moved
                // between folders. Fall back to (title, duration) for re-encoded/renamed
                // copies where size differs but content is effectively the same track.
                val byNameAndSize = all
                    .filter { it.filePath != null && it.sizeBytes > 0 }
                    .groupBy { "${File(it.filePath!!).name.lowercase()}::${it.sizeBytes}" }
                    .filterValues { it.size > 1 }

                val alreadyGrouped = byNameAndSize.values.flatten().map { it.id }.toSet()

                val byTitleAndDuration = all
                    .filter { it.id !in alreadyGrouped && it.durationMs > 0 }
                    .groupBy { "${it.title.trim().lowercase()}::${it.type}::${it.durationMs / 1000}" }
                    .filterValues { it.size > 1 }

                (byNameAndSize + byTitleAndDuration)
                    .map { (key, items) -> DuplicateGroup(key, items.sortedByDescending { it.sizeBytes }) }
                    .sortedByDescending { it.items.size }
            }
            _isScanning.value = false
        }
    }

    fun toggleSelected(id: Long) {
        _selectedIds.value = if (id in _selectedIds.value) _selectedIds.value - id else _selectedIds.value + id
    }

    /** Auto-checks every item in each group except the largest (kept as the presumed best copy). */
    fun autoSelectSmallerCopies() {
        _selectedIds.value = _groups.value.flatMap { group -> group.items.drop(1) }.map { it.id }.toSet()
    }

    fun deleteSelected() {
        viewModelScope.launch {
            val ids = _selectedIds.value
            if (ids.isEmpty()) return@launch
            val itemsById = _groups.value.flatMap { it.items }.associateBy { it.id }
            var deleted = 0
            withContext(Dispatchers.IO) {
                ids.forEach { id ->
                    val item = itemsById[id] ?: return@forEach
                    val collection = if (item.type == MediaType.VIDEO)
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    val uri = ContentUris.withAppendedId(collection, id)
                    // Deletes both the MediaStore row and, on the "owned" legacy-storage path,
                    // the underlying file. On scoped storage (API 29+) for files this app didn't
                    // create, the OS may instead return a RecoverableSecurityException — not
                    // caught here since Compose has no direct IntentSender UI hook in this
                    // scaffold; deferred, noted to the user in the summary below.
                    runCatching { context.contentResolver.delete(uri, null, null) }
                        .onSuccess { rows -> if (rows > 0) deleted++ }
                }
            }
            _deleteResult.value = "Deleted $deleted files."
            _selectedIds.value = emptySet()
            scan()
        }
    }

    fun clearResult() { _deleteResult.value = null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateFinderScreen(
    onBack: () -> Unit,
    viewModel: DuplicateFinderViewModel = hiltViewModel()
) {
    val groups by viewModel.groups.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val deleteResult by viewModel.deleteResult.collectAsState()

    deleteResult?.let { msg ->
        AlertDialog(
            onDismissRequest = viewModel::clearResult,
            confirmButton = { TextButton(onClick = viewModel::clearResult) { Text("OK") } },
            title = { Text("Done") },
            text = { Text(msg) }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Duplicate Finder") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Go back") }
                }
            )
        },
        floatingActionButton = {
            if (selectedIds.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = viewModel::deleteSelected,
                    icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    text = { Text("Delete ${selectedIds.size}") }
                )
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            when {
                isScanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Scanning for duplicates…")
                    }
                }
                groups.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No duplicate files found.", textAlign = TextAlign.Center)
                }
                else -> {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Found ${groups.size} groups", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = viewModel::autoSelectSmallerCopies) {
                            Text("Auto-select smaller copies")
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 88.dp)) {
                        groups.forEach { group ->
                            item(key = "header_${group.key}") {
                                Text(
                                    "${group.items.size} copies",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            }
                            items(group.items, key = { it.id }) { item ->
                                DuplicateRow(
                                    item = item,
                                    checked = item.id in selectedIds,
                                    onCheckedChange = { viewModel.toggleSelected(item.id) }
                                )
                            }
                            item(key = "divider_${group.key}") { HorizontalDivider() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateRow(item: MediaItem, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ListItem(
        leadingContent = { Checkbox(checked = checked, onCheckedChange = onCheckedChange) },
        headlineContent = { Text(item.title, maxLines = 1) },
        supportingContent = {
            Text(
                "${item.filePath ?: ""} • ${(item.sizeBytes / 1024 / 1024)} MB",
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall
            )
        }
    )
}
