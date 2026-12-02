package com.rafi.cyroplayer.ui.player

import android.content.Context
import android.net.Uri
import android.view.SurfaceView
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.local.CustomizationSettings
import com.rafi.cyroplayer.data.local.UserPreferencesRepository
import com.rafi.cyroplayer.domain.model.MediaItem
import com.rafi.cyroplayer.domain.model.SubtitlePosition
import com.rafi.cyroplayer.playback.AudioEffectsController
import com.rafi.cyroplayer.playback.AudioEffectsState
import com.rafi.cyroplayer.playback.AudioTrackOption
import com.rafi.cyroplayer.playback.ClipGifExporter
import com.rafi.cyroplayer.playback.GifExportResult
import com.rafi.cyroplayer.playback.PlaybackConnection
import com.rafi.cyroplayer.playback.PlaybackState
import com.rafi.cyroplayer.playback.ScreenshotController
import com.rafi.cyroplayer.playback.ScreenshotResult
import com.rafi.cyroplayer.playback.SubtitleController
import com.rafi.cyroplayer.playback.SubtitleState
import com.rafi.cyroplayer.playback.VideoEffectsController
import com.rafi.cyroplayer.playback.VideoEffectsState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

typealias PlayerUiState = PlaybackState

/**
 * Thin pass-through to the app-wide PlaybackConnection and its sibling controllers
 * (audio effects, video effects, subtitles). MiniPlayerBar and NowPlayingScreen both
 * inject this same ViewModel type but always read/write the shared singletons underneath,
 * so they never fall out of sync.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    val playbackConnection: PlaybackConnection,
    val audioEffectsController: AudioEffectsController,
    val videoEffectsController: VideoEffectsController,
    val subtitleController: SubtitleController,
    private val screenshotController: ScreenshotController,
    private val clipGifExporter: ClipGifExporter,
    private val prefsRepository: UserPreferencesRepository,
    private val bookmarkRepository: com.rafi.cyroplayer.data.repository.BookmarkRepository
) : ViewModel() {

    val customization: StateFlow<CustomizationSettings> = prefsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CustomizationSettings()
    )

    val uiState: StateFlow<PlaybackState> = playbackConnection.state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlaybackState()
    )

    val queue: StateFlow<List<MediaItem>> = playbackConnection.queue.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val effectsState: StateFlow<AudioEffectsState> = audioEffectsController.state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AudioEffectsState()
    )

    val videoEffectsState: StateFlow<VideoEffectsState> = videoEffectsController.state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VideoEffectsState()
    )

    val subtitleState: StateFlow<SubtitleState> = subtitleController.state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SubtitleState()
    )

    // ---- Basic transport ----
    fun togglePlayPause() = playbackConnection.togglePlayPause()
    fun skipNext() = playbackConnection.skipNext()
    fun skipPrevious() = playbackConnection.skipPrevious()
    fun seekTo(positionMs: Long) = playbackConnection.seekTo(positionMs)
    fun seekBy(deltaMs: Long) = playbackConnection.seekBy(deltaMs)

    // ---- Speed / pitch ----
    fun setPlaybackSpeed(speed: Float, pitch: Float = speed) =
        playbackConnection.setPlaybackSpeed(speed, pitch)

    // ---- Sleep timer ----
    fun setSleepTimer(minutes: Int) = playbackConnection.setSleepTimer(minutes)
    fun cancelSleepTimer() = playbackConnection.cancelSleepTimer()

    // ---- A-B repeat ----
    fun setRepeatPointA() = playbackConnection.setRepeatPointA()
    fun setRepeatPointB() = playbackConnection.setRepeatPointB()
    fun clearRepeatPoints() = playbackConnection.clearRepeatPoints()

    // ---- Favorite ----
    fun toggleFavoriteCurrent() = playbackConnection.toggleFavoriteCurrent()

    // ---- Mute (Xplayer-style quick toggle) ----
    fun toggleMute() = playbackConnection.toggleMute()

    // ---- Background play (continue after app task is swiped away) ----
    fun setBackgroundPlayEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setBackgroundPlayEnabled(enabled) }
    }

    // ---- Queue ----
    fun moveQueueItem(from: Int, to: Int) = playbackConnection.moveQueueItem(from, to)
    fun removeFromQueue(index: Int) = playbackConnection.removeFromQueue(index)
    fun playFromQueue(index: Int) = playbackConnection.playFromQueue(index)

    // ---- Audio track selection ----
    fun selectAudioTrack(option: AudioTrackOption) = playbackConnection.selectAudioTrack(option)

    // ---- Audio effects (equalizer / bass boost / virtualizer / reverb / volume boost) ----
    fun setEqualizerEnabled(enabled: Boolean) = audioEffectsController.setEqualizerEnabled(enabled)
    fun setBandLevel(bandIndex: Int, levelMillibel: Int) =
        audioEffectsController.setBandLevel(bandIndex, levelMillibel)
    fun applyEqualizerPreset(presetIndex: Short) = audioEffectsController.applyPreset(presetIndex)
    fun setBassBoost(enabled: Boolean, strength: Int) =
        audioEffectsController.setBassBoost(enabled, strength)
    fun setVirtualizer(enabled: Boolean, strength: Int) =
        audioEffectsController.setVirtualizer(enabled, strength)
    fun setReverbPreset(preset: Short) = audioEffectsController.setReverbPreset(preset)
    fun setVolumeBoost(extraMillibel: Int) = audioEffectsController.setVolumeBoost(extraMillibel)

    // ---- Video enhancement (brightness / contrast / RGB) ----
    fun setVideoEffectsEnabled(enabled: Boolean) = videoEffectsController.setEnabled(enabled)
    fun setVideoBrightness(value: Float) = videoEffectsController.setBrightness(value)
    fun setVideoContrast(value: Float) = videoEffectsController.setContrast(value)
    fun setVideoRgb(red: Float, green: Float, blue: Float) = videoEffectsController.setRgb(red, green, blue)
    fun resetVideoEffects() = videoEffectsController.reset()
    fun setNightMode(enabled: Boolean) = videoEffectsController.setNightMode(enabled)

    // ---- Subtitles ----
    fun loadSubtitle(uri: Uri, displayName: String) {
        viewModelScope.launch { subtitleController.loadFromUri(uri, displayName) }
    }
    fun clearSubtitle() = subtitleController.clear()
    fun setSubtitleEnabled(enabled: Boolean) = subtitleController.setEnabled(enabled)
    fun setSubtitleSizeScale(scale: Float) = subtitleController.setSizeScale(scale)
    fun setSubtitleTextColor(color: Color) = subtitleController.setTextColor(color)
    fun setSubtitleBackgroundColor(color: Color) = subtitleController.setBackgroundColor(color)
    fun setSubtitleBackgroundAlpha(alpha: Float) = subtitleController.setBackgroundAlpha(alpha)
    fun setSubtitleShadow(enabled: Boolean) = subtitleController.setShadow(enabled)
    fun setSubtitlePosition(position: SubtitlePosition) = subtitleController.setPosition(position)
    fun setSubtitleDelayMs(delayMs: Long) = subtitleController.setDelayMs(delayMs)
    fun activeSubtitleText(positionMs: Long): String? = subtitleController.activeCueText(positionMs)

    // ---- Screenshot & clip-to-GIF (Phase 5) ----

    /** Captures exactly what's on screen right now for the given video surface. */
    fun captureScreenshot(context: Context, surfaceView: SurfaceView, onResult: (ScreenshotResult) -> Unit) {
        viewModelScope.launch {
            val asJpeg = customization.value.screenshotAsJpeg
            onResult(screenshotController.capture(context, surfaceView, asJpeg))
        }
    }

    /** Builds a short animated GIF starting at the current playback position. */
    fun exportClipAsGif(context: Context, durationSeconds: Int, onResult: (GifExportResult) -> Unit) {
        val sourceUri = playbackConnection.currentMediaUri() ?: run {
            onResult(GifExportResult.Failure("Source not found."))
            return
        }
        val startMs = uiState.value.positionMs
        viewModelScope.launch {
            onResult(
                clipGifExporter.export(
                    context = context,
                    sourceUri = sourceUri,
                    startMs = startMs,
                    durationMs = durationSeconds * 1000L
                )
            )
        }
        viewModelScope.launch { prefsRepository.setLastGifDuration(durationSeconds) }
    }

    // ---- Bookmarks (Phase 6) ----
    // Named position markers inside the currently open track/video — separate from the
    // automatic "resume where you left off" tracking. Reloaded whenever the open media
    // changes, since bookmarks are per-track.

    private val _bookmarks =
        kotlinx.coroutines.flow.MutableStateFlow<List<com.rafi.cyroplayer.data.repository.Bookmark>>(emptyList())
    val bookmarks: StateFlow<List<com.rafi.cyroplayer.data.repository.Bookmark>> = _bookmarks

    private var bookmarksLoadedForMediaId: Long? = null

    /** Call when opening the bookmarks sheet — loads (or reloads) the list for the current track. */
    fun loadBookmarksForCurrentMedia() {
        val mediaId = uiState.value.currentMediaId ?: run { _bookmarks.value = emptyList(); return }
        viewModelScope.launch {
            _bookmarks.value = bookmarkRepository.getForMedia(mediaId)
            bookmarksLoadedForMediaId = mediaId
        }
    }

    /** Adds a bookmark at the current playback position. [label] defaults to the timestamp itself. */
    fun addBookmarkAtCurrentPosition(label: String? = null) {
        val mediaId = uiState.value.currentMediaId ?: return
        val positionMs = uiState.value.positionMs
        val resolvedLabel = label?.takeIf { it.isNotBlank() } ?: formatTimestamp(positionMs)
        viewModelScope.launch {
            bookmarkRepository.add(mediaId, positionMs, resolvedLabel)
            if (bookmarksLoadedForMediaId == mediaId) loadBookmarksForCurrentMedia()
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch {
            bookmarkRepository.delete(id)
            loadBookmarksForCurrentMedia()
        }
    }

    /** Jumps to a bookmark's position — same seek path as the seek bar. */
    fun seekToBookmark(bookmark: com.rafi.cyroplayer.data.repository.Bookmark) = seekTo(bookmark.positionMs)

    private fun formatTimestamp(ms: Long): String {
        val totalSeconds = ms / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
