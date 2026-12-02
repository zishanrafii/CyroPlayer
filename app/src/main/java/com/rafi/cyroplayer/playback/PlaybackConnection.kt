package com.rafi.cyroplayer.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.rafi.cyroplayer.data.repository.MediaStatsRepository
import com.rafi.cyroplayer.domain.model.MediaItem as DomainMediaItem
import com.rafi.cyroplayer.domain.model.MediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** A/B repeat loop points, in milliseconds. Both null = no loop active. */
data class ABRepeatPoints(val pointAMs: Long? = null, val pointBMs: Long? = null)

/** One selectable audio track, as read from the current media's Tracks. */
data class AudioTrackOption(
    val group: Tracks.Group,
    val trackIndexInGroup: Int,
    val label: String,
    val isSelected: Boolean
)

data class PlaybackState(
    val currentMediaId: Long? = null,
    val currentTitle: String? = null,
    val currentArtist: String? = null,
    val artworkUri: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isVideo: Boolean = false,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val isFavorite: Boolean = false,
    val sleepTimerEndAtMs: Long? = null,
    val abRepeat: ABRepeatPoints = ABRepeatPoints(),
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val isMuted: Boolean = false
)

private const val PREFS_NAME = "cyro_playback_prefs"
private const val PREF_AUDIO_LANGUAGE = "preferred_audio_language"

/**
 * App-wide singleton that owns the single MediaController connection to PlaybackService.
 * Both the mini player and the Now Playing screen read from the same `state` flow and
 * call the same control methods here, so they always stay in sync — there's exactly
 * one source of truth for "what's playing right now".
 */
@Singleton
class PlaybackConnection @Inject constructor(
    @ApplicationContext private val context: Context,
    private val statsRepository: MediaStatsRepository,
    private val subtitleController: SubtitleController
) {
    private var controller: MediaController? = null
    private var positionTicker: Job? = null
    private var sleepTimerJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    // MediaController.Builder(...).buildAsync() connects asynchronously — `controller` stays
    // null until that finishes (typically tens of milliseconds, but real on a cold app start).
    // If the user taps play before it resolves, a plain `controller?.apply { ... }` call would
    // silently drop the entire play request: no error, nothing happens, the person just sees
    // nothing play. This holds the most recent play intent and replays it the moment the
    // controller becomes available, so a tap right after cold start still works.
    private var pendingPlayAction: (() -> Unit)? = null

    private fun runOrQueue(action: () -> Unit) {
        val c = controller
        if (c != null) action() else pendingPlayAction = action
    }

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _queue = MutableStateFlow<List<DomainMediaItem>>(emptyList())
    val queue: StateFlow<List<DomainMediaItem>> = _queue.asStateFlow()

    init {
        connect()
    }

    private fun connect() {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                val c = future.get()
                controller = c
                // Apply any remembered audio-language preference to new playback sessions.
                prefs.getString(PREF_AUDIO_LANGUAGE, null)?.let { lang ->
                    c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
                        .setPreferredAudioLanguage(lang)
                        .build()
                }
                attachListener(c)
                // A play() call that arrived before the connection finished is waiting here —
                // run it now instead of leaving it silently dropped.
                pendingPlayAction?.invoke()
                pendingPlayAction = null
            },
            MoreExecutors.directExecutor()
        )
    }

    private fun attachListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) startPositionTicker() else positionTicker?.cancel()
                pushWidgetState()
            }

            override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
                _state.value = _state.value.copy(
                    currentTitle = mediaMetadata.title?.toString(),
                    currentArtist = mediaMetadata.artist?.toString(),
                    artworkUri = mediaMetadata.artworkUri?.toString(),
                    durationMs = controller.duration.coerceAtLeast(0L)
                )
                pushWidgetState()
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val mediaId = mediaItem?.mediaId?.toLongOrNull()
                subtitleController.onMediaChanged()
                _state.value = _state.value.copy(
                    currentMediaId = mediaId,
                    // Clear any A-B loop when the track itself changes — the points no
                    // longer make sense for a different piece of media.
                    abRepeat = ABRepeatPoints(),
                    audioTracks = emptyList()
                )
                if (mediaId != null) {
                    scope.launch {
                        statsRepository.recordPlay(mediaId)
                        _state.value = _state.value.copy(isFavorite = statsRepository.isFavorite(mediaId))
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                _state.value = _state.value.copy(audioTracks = buildAudioTrackOptions(tracks))
            }
        })
    }

    private fun buildAudioTrackOptions(tracks: Tracks): List<AudioTrackOption> {
        val options = mutableListOf<AudioTrackOption>()
        tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { group ->
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val label = format.language?.uppercase()
                    ?: format.label
                    ?: "Track ${options.size + 1}"
                options += AudioTrackOption(
                    group = group,
                    trackIndexInGroup = i,
                    label = label,
                    isSelected = group.isTrackSelected(i)
                )
            }
        }
        return options
    }

    private fun startPositionTicker() {
        positionTicker?.cancel()
        positionTicker = scope.launch {
            while (true) {
                controller?.let { c ->
                    val position = c.currentPosition.coerceAtLeast(0L)
                    _state.value = _state.value.copy(
                        positionMs = position,
                        durationMs = c.duration.coerceAtLeast(0L)
                    )
                    // A-B repeat: once playback reaches point B, jump back to point A.
                    val ab = _state.value.abRepeat
                    if (ab.pointAMs != null && ab.pointBMs != null && position >= ab.pointBMs) {
                        c.seekTo(ab.pointAMs)
                    }
                }
                delay(250)
            }
        }
    }

    private fun pushWidgetState() {
        val s = _state.value
        com.rafi.cyroplayer.widget.WidgetUpdater.push(
            context = context,
            title = s.currentTitle,
            artist = s.currentArtist,
            isPlaying = s.isPlaying,
            hasMedia = s.currentTitle != null
        )
    }

    /** Loads a whole library list into the queue and starts playing at [startIndex]. */
    fun playQueue(items: List<DomainMediaItem>, startIndex: Int) {
        _queue.value = items
        val playable = items.map { it.toPlayableItem() }
        // isVideo flips immediately (not inside the queued action) so the Now Playing screen
        // shows the right layout right away even if actual playback starts a beat later.
        _state.value = _state.value.copy(isVideo = items[startIndex].type == MediaType.VIDEO)
        runOrQueue {
            controller?.apply {
                setMediaItems(playable, startIndex, 0L)
                prepare()
                play()
            }
        }
    }

    /** Plays a network URL directly — direct video/audio links, WebDAV, FTP, SMB, RTSP. */
    fun playNetworkUrl(uri: android.net.Uri, title: String, isVideo: Boolean = true) {
        _queue.value = emptyList()
        val mediaItem = androidx.media3.common.MediaItem.Builder()
            .setMediaId(uri.toString())
            .setUri(uri)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder().setTitle(title).build()
            )
            .build()
        _state.value = _state.value.copy(isVideo = isVideo, currentMediaId = null)
        runOrQueue {
            controller?.apply {
                setMediaItem(mediaItem)
                prepare()
                play()
            }
        }
    }

    /** Plays a parsed IPTV/M3U channel list as a queue, starting at [startIndex]. */
    fun playNetworkPlaylist(channels: List<com.rafi.cyroplayer.domain.model.IptvChannel>, startIndex: Int) {
        _queue.value = emptyList()
        val mediaItems = channels.map { channel ->
            androidx.media3.common.MediaItem.Builder()
                .setMediaId(channel.streamUrl)
                .setUri(channel.streamUrl)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder().setTitle(channel.title).build()
                )
                .build()
        }
        _state.value = _state.value.copy(isVideo = true, currentMediaId = null)
        runOrQueue {
            controller?.apply {
                setMediaItems(mediaItems, startIndex, 0L)
                prepare()
                play()
            }
        }
    }

    fun togglePlayPause() {
        controller?.let { c -> if (c.isPlaying) c.pause() else c.play() }
    }

    fun skipNext() = controller?.seekToNext()

    fun skipPrevious() = controller?.seekToPrevious()

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        _state.value = _state.value.copy(positionMs = positionMs)
    }

    /** Relative seek, e.g. for double-tap ±10s gestures. Clamped to [0, duration]. */
    fun seekBy(deltaMs: Long) {
        val c = controller ?: return
        val target = (c.currentPosition + deltaMs).coerceIn(0L, c.duration.coerceAtLeast(0L))
        seekTo(target)
    }

    // ---- Playback speed / pitch (0.25x-4x) ----

    fun setPlaybackSpeed(speed: Float, pitch: Float = speed) {
        controller?.playbackParameters = PlaybackParameters(speed, pitch)
        _state.value = _state.value.copy(speed = speed, pitch = pitch)
    }

    // ---- Sleep timer ----

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        val endAt = System.currentTimeMillis() + minutes * 60_000L
        _state.value = _state.value.copy(sleepTimerEndAtMs = endAt)
        sleepTimerJob = scope.launch {
            delay(minutes * 60_000L)
            controller?.pause()
            _state.value = _state.value.copy(sleepTimerEndAtMs = null)
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _state.value = _state.value.copy(sleepTimerEndAtMs = null)
    }

    // ---- A-B repeat ----

    fun setRepeatPointA() {
        _state.value = _state.value.copy(
            abRepeat = _state.value.abRepeat.copy(pointAMs = _state.value.positionMs)
        )
    }

    fun setRepeatPointB() {
        _state.value = _state.value.copy(
            abRepeat = _state.value.abRepeat.copy(pointBMs = _state.value.positionMs)
        )
    }

    fun clearRepeatPoints() {
        _state.value = _state.value.copy(abRepeat = ABRepeatPoints())
    }

    // ---- Favorites (current track) ----

    fun toggleFavoriteCurrent() {
        val mediaId = _state.value.currentMediaId ?: return
        scope.launch {
            statsRepository.toggleFavorite(mediaId)
            _state.value = _state.value.copy(isFavorite = statsRepository.isFavorite(mediaId))
        }
    }

    // ---- Audio track selection ----

    fun selectAudioTrack(option: AudioTrackOption) {
        val c = controller ?: return
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndexInGroup))
            .build()
        // Remember the chosen language so the next video/track defaults to it too.
        c.currentTracks.groups.firstOrNull { it == option.group }
            ?.getTrackFormat(option.trackIndexInGroup)?.language?.let { lang ->
                prefs.edit().putString(PREF_AUDIO_LANGUAGE, lang).apply()
            }
    }

    // ---- Queue management ----

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        controller?.moveMediaItem(fromIndex, toIndex)
        _queue.value = _queue.value.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
    }

    fun removeFromQueue(index: Int) {
        controller?.removeMediaItem(index)
        _queue.value = _queue.value.toMutableList().apply { removeAt(index) }
    }

    fun playFromQueue(index: Int) {
        controller?.seekTo(index, 0L)
        controller?.play()
    }

    // ---- Mute (Xplayer-style quick toggle, independent of system/media volume) ----

    private var volumeBeforeMute = 1f

    fun toggleMute() {
        val c = controller ?: return
        if (_state.value.isMuted) {
            c.volume = volumeBeforeMute
            _state.value = _state.value.copy(isMuted = false)
        } else {
            volumeBeforeMute = c.volume.takeIf { it > 0f } ?: 1f
            c.volume = 0f
            _state.value = _state.value.copy(isMuted = true)
        }
    }

    /** Exposes the live controller for PlayerView binding (video surface). Null until connected. */
    fun rawController(): MediaController? = controller

    /** The actual playable Uri (local file or network) of whatever is loaded right now —
     *  used by screenshot/GIF export, which need the real source rather than just the id. */
    fun currentMediaUri(): android.net.Uri? =
        controller?.currentMediaItem?.localConfiguration?.uri

    fun release() {
        positionTicker?.cancel()
        sleepTimerJob?.cancel()
        controller?.release()
        controller = null
    }
}
