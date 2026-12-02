package com.rafi.cyroplayer.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.rafi.cyroplayer.domain.model.MediaItem
import com.rafi.cyroplayer.domain.model.MediaType
import com.rafi.cyroplayer.domain.model.VideoFolder
import com.rafi.cyroplayer.ui.components.AddToPlaylistSheet

enum class LibraryTab { SONGS, VIDEOS, SEARCH }

@Composable
fun LibraryScreen(
    tab: LibraryTab,
    onItemClick: (Long) -> Unit,
    onSettingsClick: (() -> Unit)? = null,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val filter by viewModel.filter.collectAsState()
    var itemForPlaylistSheet by remember { mutableStateOf<MediaItem?>(null) }
    var query by remember { mutableStateOf("") }
    // Xplayer-style: Videos opens on a folder list; tapping a folder drills into its
    // videos. Songs/Search are unaffected — still a single flat list.
    var openFolder by remember { mutableStateOf<VideoFolder?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (openFolder != null) {
                IconButton(onClick = { openFolder = null }, modifier = Modifier.padding(start = 4.dp)) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back to folders")
                }
            }
            Text(
                text = openFolder?.name ?: when (tab) {
                    LibraryTab.SONGS -> "Music"
                    LibraryTab.VIDEOS -> "Videos"
                    LibraryTab.SEARCH -> "Search"
                },
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(20.dp).weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (onSettingsClick != null && openFolder == null) {
                IconButton(onClick = onSettingsClick, modifier = Modifier.padding(end = 12.dp)) {
                    Icon(Icons.Filled.Settings, contentDescription = "Library and privacy settings")
                }
            }
        }
        if (tab == LibraryTab.SEARCH) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    viewModel.onSearchQueryChanged(it)
                },
                label = { Text("Search music or videos") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
        // Favorites/Recent/Most-played filters only make sense for the Songs list.
        if (tab == LibraryTab.SONGS) {
            LibraryFilterChips(
                selected = filter,
                onSelect = { viewModel.setFilter(it) }
            )
            Spacer(Modifier.height(8.dp))
        }

        when {
            tab == LibraryTab.VIDEOS && openFolder == null -> {
                val folders by viewModel.videoFolders.collectAsState()
                if (folders.isEmpty()) {
                    EmptyState(tab, null)
                } else {
                    LazyColumn {
                        items(folders, key = { it.path }) { folder ->
                            FolderRow(folder = folder, onClick = { openFolder = folder })
                            HorizontalDivider()
                        }
                    }
                }
            }
            tab == LibraryTab.VIDEOS -> {
                val folder = openFolder!!
                val folderItems = remember(folder.path) { viewModel.videosInFolder(folder.path) }
                if (folderItems.isEmpty()) {
                    EmptyState(tab, null)
                } else {
                    LazyColumn {
                        items(folderItems, key = { it.id }) { item ->
                            MediaRow(
                                item = item,
                                isFavorite = favoriteIds.contains(item.id),
                                onClick = {
                                    viewModel.playItemInList(folderItems, item.id)
                                    onItemClick(item.id)
                                },
                                onLongPress = { itemForPlaylistSheet = item },
                                onToggleFavorite = { viewModel.toggleFavorite(item.id) }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
            else -> {
                val items by viewModel.itemsFor(tab).collectAsState()
                if (items.isEmpty()) {
                    EmptyState(tab, filter.takeIf { tab == LibraryTab.SONGS })
                } else {
                    LazyColumn {
                        items(items, key = { it.id }) { item ->
                            MediaRow(
                                item = item,
                                isFavorite = favoriteIds.contains(item.id),
                                onClick = {
                                    viewModel.playItem(tab, item.id)
                                    onItemClick(item.id)
                                },
                                onLongPress = { itemForPlaylistSheet = item },
                                onToggleFavorite = { viewModel.toggleFavorite(item.id) }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    // Long-press on a Song/Video row opens this sheet to add it into a playlist.
    itemForPlaylistSheet?.let { item ->
        AddToPlaylistSheet(item = item, onDismiss = { itemForPlaylistSheet = null })
    }
}

@Composable
private fun LibraryFilterChips(selected: LibraryFilter, onSelect: (LibraryFilter) -> Unit) {
    val options = listOf(
        LibraryFilter.ALL to "All",
        LibraryFilter.FAVORITES to "Favorites",
        LibraryFilter.RECENT to "Recently played",
        LibraryFilter.MOST_PLAYED to "Most played"
    )
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp)
    ) {
        items(options) { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(label) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(folder: VideoFolder, onClick: () -> Unit) {
    ListItem(
        leadingContent = {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (folder.thumbnailUri != null) {
                    AsyncImage(model = folder.thumbnailUri, contentDescription = null, modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                        Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
        },
        headlineContent = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text("${folder.videoCount} videos") },
        modifier = Modifier.combinedClickable(onClick = onClick)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaRow(
    item: MediaItem,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    ListItem(
        leadingContent = { Thumbnail(item) },
        headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { item.artist?.let { Text(it, maxLines = 1) } },
        trailingContent = {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Add to or remove from favorites",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else LocalContentColor.current
                )
            }
        },
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongPress)
    )
}

@Composable
private fun Thumbnail(item: MediaItem) {
    Box(
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (item.albumArtUri != null) {
            AsyncImage(
                model = item.albumArtUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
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
}

@Composable
private fun EmptyState(tab: LibraryTab, filter: LibraryFilter?) {
    // An empty screen is an invitation to act, not just a blank space.
    val message = when {
        tab == LibraryTab.SONGS && filter == LibraryFilter.FAVORITES ->
            "No favorites yet. Tap the heart icon on a song to add it here."
        tab == LibraryTab.SONGS && filter == LibraryFilter.RECENT ->
            "Nothing has been played yet."
        tab == LibraryTab.SONGS && filter == LibraryFilter.MOST_PLAYED ->
            "Not enough listening history yet. Play some music to see it here."
        tab == LibraryTab.SONGS -> "No songs found. Allow media access if your device contains audio files."
        tab == LibraryTab.VIDEOS -> "No videos found."
        else -> "Type to search your library."
    }
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}
