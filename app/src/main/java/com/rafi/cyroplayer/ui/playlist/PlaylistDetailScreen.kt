package com.rafi.cyroplayer.ui.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.rafi.cyroplayer.domain.model.MediaType

@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    playlistName: String,
    onBack: () -> Unit,
    onItemClick: () -> Unit,
    viewModel: PlaylistViewModel = hiltViewModel()
) {
    val items by viewModel.playlistItems.collectAsState()

    LaunchedEffect(playlistId) { viewModel.loadPlaylistItems(playlistId) }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Go back")
            }
            Text(playlistName, style = MaterialTheme.typography.headlineLarge)
        }

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "This playlist is empty. Touch and hold a song or video to add it.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn {
                items(items, key = { it.id }) { item ->
                    ListItem(
                        leadingContent = {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))) {
                                if (item.albumArtUri != null) {
                                    AsyncImage(model = item.albumArtUri, contentDescription = null, modifier = Modifier.fillMaxSize())
                                } else {
                                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                                        Icon(
                                            if (item.type == MediaType.VIDEO) Icons.Filled.MovieCreation else Icons.Filled.MusicNote,
                                            contentDescription = null,
                                            modifier = Modifier.align(Alignment.Center)
                                        )
                                    }
                                }
                            }
                        },
                        headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = {
                            IconButton(onClick = { viewModel.removeItem(playlistId, item.id) }) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove")
                            }
                        },
                        modifier = Modifier.clickable {
                            val index = items.indexOf(item)
                            viewModel.playFromPlaylist(index)
                            onItemClick()
                        }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
