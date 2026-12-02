package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.ui.player.PlayerViewModel

/**
 * Lists bookmarks for whatever's currently playing, lets the user jump to one, add a new
 * one at the current position (with an optional custom label), or delete one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarkSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val bookmarks by viewModel.bookmarks.collectAsState()
    var labelInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.loadBookmarksForCurrentMedia() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(20.dp)) {
            Text("Bookmarks", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    label = { Text("Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    viewModel.addBookmarkAtCurrentPosition(labelInput)
                    labelInput = ""
                }) { Text("Add") }
            }

            Spacer(Modifier.height(16.dp))

            if (bookmarks.isEmpty()) {
                Text(
                    "No bookmarks yet. Tap Add above to bookmark the current position.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(bookmarks, key = { it.id }) { bookmark ->
                        ListItem(
                            headlineContent = { Text(bookmark.label) },
                            leadingContent = {
                                IconButton(onClick = {
                                    viewModel.seekToBookmark(bookmark)
                                    onDismiss()
                                }) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play") }
                            },
                            trailingContent = {
                                IconButton(onClick = { viewModel.deleteBookmark(bookmark.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete")
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
