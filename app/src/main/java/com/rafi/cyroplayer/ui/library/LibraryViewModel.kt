package com.rafi.cyroplayer.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.repository.MediaRepository
import com.rafi.cyroplayer.data.repository.MediaStatsRepository
import com.rafi.cyroplayer.domain.model.MediaItem
import com.rafi.cyroplayer.domain.model.VideoFolder
import com.rafi.cyroplayer.playback.PlaybackConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** "All / Favorites / Recently played / Most played" — applies only to the Songs tab. */
enum class LibraryFilter { ALL, FAVORITES, RECENT, MOST_PLAYED }

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val statsRepository: MediaStatsRepository,
    private val playbackConnection: PlaybackConnection
) : ViewModel() {

    private val songs = MutableStateFlow<List<MediaItem>>(emptyList())
    private val videos = MutableStateFlow<List<MediaItem>>(emptyList())
    private val searchResults = MutableStateFlow<List<MediaItem>>(emptyList())

    private val _filter = MutableStateFlow(LibraryFilter.ALL)
    val filter: StateFlow<LibraryFilter> = _filter.asStateFlow()

    private val _filteredSongs = MutableStateFlow<List<MediaItem>>(emptyList())
    val filteredSongs: StateFlow<List<MediaItem>> = _filteredSongs.asStateFlow()

    /** Ids of favorited media, for showing filled/outline hearts on any row across tabs. */
    val favoriteIds: StateFlow<Set<Long>> = statsRepository.favoriteIds

    /** Xplayer-style folder list shown first on the Videos tab — grouped in-memory from
     * [videos], never touches MediaMetadataRetriever (see MediaRepository.groupVideosByFolder). */
    private val _videoFolders = MutableStateFlow<List<VideoFolder>>(emptyList())
    val videoFolders: StateFlow<List<VideoFolder>> = _videoFolders.asStateFlow()

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                songs.value = repository.scanAudio()
                videos.value = repository.scanVideo()
                _videoFolders.value = repository.groupVideosByFolder(videos.value)
            }
            statsRepository.refreshFavorites()
            applyFilter(LibraryFilter.ALL)
        }
    }

    fun setFilter(filter: LibraryFilter) {
        _filter.value = filter
        viewModelScope.launch { applyFilter(filter) }
    }

    private suspend fun applyFilter(filter: LibraryFilter) {
        _filteredSongs.value = when (filter) {
            LibraryFilter.ALL -> songs.value
            LibraryFilter.FAVORITES -> statsRepository.favorites()
            LibraryFilter.RECENT -> statsRepository.recentlyPlayed()
            LibraryFilter.MOST_PLAYED -> statsRepository.mostPlayed()
        }
    }

    fun toggleFavorite(mediaId: Long) {
        viewModelScope.launch {
            statsRepository.toggleFavorite(mediaId)
            applyFilter(_filter.value) // keep the visible list (e.g. Favorites tab) in sync
        }
    }

    fun itemsFor(tab: LibraryTab): StateFlow<List<MediaItem>> = when (tab) {
        LibraryTab.SONGS -> filteredSongs
        LibraryTab.VIDEOS -> videos.asStateFlow()
        LibraryTab.SEARCH -> searchResults.asStateFlow()
    }

    fun onSearchQueryChanged(query: String) {
        searchResults.value = (songs.value + videos.value).filter {
            it.title.contains(query, ignoreCase = true)
        }
    }

    /** Tapping a row loads the whole visible tab as the queue, starting at that item. */
    fun playItem(tab: LibraryTab, itemId: Long) {
        val list = itemsFor(tab).value
        val index = list.indexOfFirst { it.id == itemId }
        if (index >= 0) playbackConnection.playQueue(list, index)
    }

    /** Videos inside one folder — filtered from the already-scanned [videos] list, so drilling
     * into a folder does not re-hit MediaStore or MediaMetadataRetriever. */
    fun videosInFolder(path: String): List<MediaItem> =
        videos.value.filter { it.filePath != null && File(it.filePath).parent == path }

    /** Tapping a row inside a folder loads that folder's videos as the queue. */
    fun playItemInList(list: List<MediaItem>, itemId: Long) {
        val index = list.indexOfFirst { it.id == itemId }
        if (index >= 0) playbackConnection.playQueue(list, index)
    }
}
