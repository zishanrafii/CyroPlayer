package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.ui.player.PlayerViewModel

/**
 * Shows the current play queue with the now-playing item highlighted. Move-up/move-down
 * buttons handle reordering (simpler and more reliable across devices than drag handles),
 * and each row can be removed or tapped to jump straight to it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val queue by viewModel.queue.collectAsState()
    val playbackState by viewModel.uiState.collectAsState()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).heightIn(max = 480.dp)) {
            Text(
                "Now playing — Queue",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            if (queue.isEmpty()) {
                Text("The queue is empty.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(24.dp))
                return@Column
            }
            LazyColumn {
                itemsIndexed(queue, key = { _, item -> item.id }) { index, item ->
                    val isCurrent = item.id == playbackState.currentMediaId
                    ListItem(
                        leadingContent = {
                            Icon(
                                Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = if (isCurrent) MaterialTheme.colorScheme.primary
                                else LocalContentColor.current
                            )
                        },
                        headlineContent = {
                            Text(
                                item.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        supportingContent = { item.artist?.let { Text(it, maxLines = 1) } },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (index > 0) viewModel.moveQueueItem(index, index - 1) },
                                    enabled = index > 0
                                ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up") }
                                IconButton(
                                    onClick = {
                                        if (index < queue.lastIndex) viewModel.moveQueueItem(index, index + 1)
                                    },
                                    enabled = index < queue.lastIndex
                                ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down") }
                                IconButton(onClick = { viewModel.removeFromQueue(index) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove from queue")
                                }
                            }
                        },
                        modifier = Modifier.clickable { viewModel.playFromQueue(index) }
                    )
                    HorizontalDivider()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
