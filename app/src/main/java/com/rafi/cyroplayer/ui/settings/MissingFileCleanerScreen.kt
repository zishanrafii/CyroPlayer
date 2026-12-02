package com.rafi.cyroplayer.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.local.AppDatabase
import com.rafi.cyroplayer.data.repository.MediaRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** A mediaId that's referenced somewhere in the DB (favorites/history and/or a playlist) but no longer exists in MediaStore. */
data class MissingMediaRef(val mediaId: Long, val inFavoritesOrHistory: Boolean, val inPlaylists: Boolean)

@HiltViewModel
class MissingFileCleanerViewModel @Inject constructor(
    private val db: AppDatabase,
    private val mediaRepository: MediaRepository
) : ViewModel() {

    private val _missing = MutableStateFlow<List<MissingMediaRef>>(emptyList())
    val missing: StateFlow<List<MissingMediaRef>> = _missing.asStateFlow()

    private val _isScanning = MutableStateFlow(true)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _cleanedCount = MutableStateFlow<Int?>(null)
    val cleanedCount: StateFlow<Int?> = _cleanedCount.asStateFlow()

    init { scan() }

    fun scan() {
        viewModelScope.launch {
            _isScanning.value = true
            _missing.value = withContext(Dispatchers.IO) {
                val existingIds = (mediaRepository.scanAudioRaw() + mediaRepository.scanVideoRaw())
                    .map { it.id }.toSet()
                val statsIds = db.mediaStatsDao().getAllReferencedMediaIds().toSet()
                val playlistIds = db.playlistDao().getAllReferencedMediaIds().toSet()
                (statsIds + playlistIds)
                    .filter { it !in existingIds }
                    .map { id -> MissingMediaRef(id, id in statsIds, id in playlistIds) }
            }
            _isScanning.value = false
        }
    }

    fun cleanAll() {
        viewModelScope.launch {
            val toClean = _missing.value
            if (toClean.isEmpty()) return@launch
            withContext(Dispatchers.IO) {
                toClean.forEach { ref ->
                    if (ref.inFavoritesOrHistory) db.mediaStatsDao().delete(ref.mediaId)
                    if (ref.inPlaylists) db.playlistDao().removeItemEverywhere(ref.mediaId)
                }
            }
            _cleanedCount.value = toClean.size
            scan()
        }
    }

    fun clearResult() { _cleanedCount.value = null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissingFileCleanerScreen(
    onBack: () -> Unit,
    viewModel: MissingFileCleanerViewModel = hiltViewModel()
) {
    val missing by viewModel.missing.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val cleanedCount by viewModel.cleanedCount.collectAsState()

    cleanedCount?.let { count ->
        AlertDialog(
            onDismissRequest = viewModel::clearResult,
            confirmButton = { TextButton(onClick = viewModel::clearResult) { Text("OK") } },
            title = { Text("Cleanup complete") },
            text = { Text("Removed $count entries.") }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Missing File Cleaner") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Go back") }
                }
            )
        },
        floatingActionButton = {
            if (missing.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = viewModel::cleanAll,
                    icon = { Icon(Icons.Filled.CleaningServices, contentDescription = null) },
                    text = { Text("Clean all") }
                )
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            Text(
                "Songs and videos deleted from your device but still listed in Favorites, History, or Playlists appear here.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            when {
                isScanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                missing.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No missing file entries. Everything looks good.", textAlign = TextAlign.Center)
                }
                else -> LazyColumn {
                    items(missing, key = { it.mediaId }) { ref ->
                        ListItem(
                            leadingContent = { Icon(Icons.Filled.BrokenImage, contentDescription = null) },
                            headlineContent = { Text("Media ID: ${ref.mediaId}") },
                            supportingContent = {
                                val where = buildList {
                                    if (ref.inFavoritesOrHistory) add("Favorites/History")
                                    if (ref.inPlaylists) add("Playlist")
                                }.joinToString(", ")
                                Text("Found in: $where")
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
