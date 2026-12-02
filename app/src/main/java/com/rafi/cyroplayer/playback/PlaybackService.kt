package com.rafi.cyroplayer.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rafi.cyroplayer.R
import com.rafi.cyroplayer.data.local.UserPreferencesRepository
import com.rafi.cyroplayer.data.repository.MediaStatsRepository
import com.rafi.cyroplayer.playback.network.CyroDataSourceFactory
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val ACTION_TOGGLE_FAVORITE = "com.rafi.cyroplayer.TOGGLE_FAVORITE"

/**
 * Runs playback in the background and exposes controls to the notification / lock screen
 * via MediaSession. This is the engine behind both audio and video playback — the UI
 * (Now Playing screen) just attaches a MediaController to this session.
 *
 * Phase 5 adds one customization to the system media notification: an optional favorite
 * (♥) toggle button, shown via a custom MediaSession command button. This is the layer
 * media3's DefaultMediaNotificationProvider actually supports customizing — media
 * notifications otherwise use a fixed system-styled layout (MediaStyle), so a full custom
 * notification skin isn't something Media3 exposes without replacing the notification
 * provider wholesale, which would risk lock-screen/Android-Auto compatibility more than
 * it's worth for Phase 5's scope.
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject lateinit var audioEffectsController: AudioEffectsController
    @Inject lateinit var videoEffectsController: VideoEffectsController
    @Inject lateinit var statsRepository: MediaStatsRepository
    @Inject lateinit var prefsRepository: UserPreferencesRepository

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var showFavoriteAction = true
    @Volatile private var backgroundPlayEnabled = true

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val mediaSourceFactory = DefaultMediaSourceFactory(CyroDataSourceFactory(this))
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()

        val favoriteCommand = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)

        val session = MediaSession.Builder(this, player)
            // Without this, media3 falls back to its default BitmapLoader, which decodes
            // artwork at full resolution and can OOM-crash on oversized embedded/legacy
            // MediaStore album art — see SafeAlbumArtBitmapLoader for details.
            .setBitmapLoader(SafeAlbumArtBitmapLoader(contentResolver))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon()
                        .add(favoriteCommand)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    if (customCommand.customAction == ACTION_TOGGLE_FAVORITE) {
                        val mediaId = session.player.currentMediaItem?.mediaId?.toLongOrNull()
                        if (mediaId != null) {
                            serviceScope.launch {
                                statsRepository.toggleFavorite(mediaId)
                                refreshCustomLayout(mediaId)
                            }
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    return super.onCustomCommand(session, controller, customCommand, args)
                }
            })
            .build()
        mediaSession = session

        // Audio session id is assigned at creation and stable for the player's lifetime —
        // safe to attach the DSP chain (equalizer/bass boost/etc.) right away.
        audioEffectsController.attach(player.audioSessionId)
        videoEffectsController.attach(player)

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                serviceScope.launch { refreshCustomLayout(mediaItem?.mediaId?.toLongOrNull()) }
            }
        })

        // Re-applies the notification layout whenever the user flips the "show favorite
        // button" setting, without needing to restart playback.
        serviceScope.launch {
            prefsRepository.settings.collect { settings ->
                showFavoriteAction = settings.notificationShowFavorite
                backgroundPlayEnabled = settings.backgroundPlayEnabled
                refreshCustomLayout(session.player.currentMediaItem?.mediaId?.toLongOrNull())
            }
        }
    }

    /** "Background Play" preference: when the app's task is swiped away from Recents, either
     * let playback keep going in the background (default Xplayer-style behavior) or pause it,
     * per the user's toggle in the player controls. */
    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val player = mediaSession?.player
        if (!backgroundPlayEnabled && player?.isPlaying == true) {
            player.pause()
        }
        super.onTaskRemoved(rootIntent)
    }

    private suspend fun refreshCustomLayout(mediaId: Long?) {
        val session = mediaSession ?: return
        if (!showFavoriteAction) {
            session.setCustomLayout(emptyList())
            return
        }
        val isFavorite = mediaId?.let { statsRepository.isFavorite(it) } ?: false
        val button = CommandButton.Builder()
            .setDisplayName(if (isFavorite) "Remove from favorites" else "Add to favorites")
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
            .setIconResId(if (isFavorite) R.drawable.ic_notif_favorite_filled else R.drawable.ic_notif_favorite_outline)
            .build()
        session.setCustomLayout(listOf(button))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        audioEffectsController.detach()
        videoEffectsController.detach()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
