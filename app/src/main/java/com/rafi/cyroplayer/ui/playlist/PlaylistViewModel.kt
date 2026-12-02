package com.rafi.cyroplayer.ui.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.local.PlaylistEntity
import com.rafi.cyroplayer.data.repository.PlaylistRepository
import com.rafi.cyroplayer.domain.model.MediaItem
import com.rafi.cyroplayer.playback.PlaybackConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistViewModel @Inject constructor(
    private val repository: PlaylistRepository,
    private val playbackConnection: PlaybackConnection
) : ViewModel() {

    private val _playlists = MutableStateFlow<List<PlaylistEntity>>(emptyList())
    val playlists: StateFlow<List<PlaylistEntity>> = _playlists.asStateFlow()

    private val _playlistItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val playlistItems: StateFlow<List<MediaItem>> = _playlistItems.asStateFlow()

    init {
        refreshPlaylists()
    }

    fun refreshPlaylists() {
        viewModelScope.launch { _playlists.value = repository.getAllPlaylists() }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name.trim())
            refreshPlaylists()
        }
    }

    fun addItemToPlaylist(playlistId: Long, mediaId: Long) {
        viewModelScope.launch { repository.addToPlaylist(playlistId, mediaId) }
    }

    fun loadPlaylistItems(playlistId: Long) {
        viewModelScope.launch { _playlistItems.value = repository.getPlaylistItems(playlistId) }
    }

    fun removeItem(playlistId: Long, mediaId: Long) {
        viewModelScope.launch {
            repository.removeFromPlaylist(playlistId, mediaId)
            loadPlaylistItems(playlistId)
        }
    }

    fun playFromPlaylist(startIndex: Int) {
        playbackConnection.playQueue(_playlistItems.value, startIndex)
    }
}
