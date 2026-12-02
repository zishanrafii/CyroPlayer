package com.rafi.cyroplayer.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.rafi.cyroplayer.playback.GifExportResult
import com.rafi.cyroplayer.playback.ScreenshotResult
import com.rafi.cyroplayer.ui.components.AudioTrackSheet
import com.rafi.cyroplayer.ui.components.EqualizerSheet
import com.rafi.cyroplayer.ui.components.PlaybackSpeedSheet
import com.rafi.cyroplayer.ui.components.QueueSheet
import com.rafi.cyroplayer.ui.components.SleepTimerSheet
import com.rafi.cyroplayer.ui.components.BookmarkSheet
import com.rafi.cyroplayer.ui.components.SubtitleOverlay
import com.rafi.cyroplayer.ui.components.SubtitleSheet
import com.rafi.cyroplayer.ui.components.VideoEnhanceSheet
import com.rafi.cyroplayer.ui.theme.Amber
import com.rafi.cyroplayer.ui.theme.Charcoal
import kotlinx.coroutines.delay

private enum class ActiveSheet { NONE, EQUALIZER, SLEEP_TIMER, SPEED, QUEUE, SUBTITLE, AUDIO_TRACK, VIDEO_ENHANCE, GIF_DURATION, BOOKMARK, MORE_OPTIONS }

/**
 * Signature moment of the app: for audio, a slowly spinning disc with a warm gradient glow
 * behind it — a nod to a physical record rather than a generic flat album-art square.
 * For video, this same space becomes the real video surface (Media3 PlayerView),
 * bound to the exact same controller the mini player uses.
 */
@Composable
fun NowPlayingScreen(
    onCollapse: () -> Unit,
    onOpenTrimmer: (mediaUri: String, isVideo: Boolean) -> Unit = { _, _ -> },
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val videoEffectsState by viewModel.videoEffectsState.collectAsState()
    val customization by viewModel.customization.collectAsState()
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    // Hoisted here (rather than owned inside VideoGestureLayer) so the lock button in the
    // bottom transport row, the Auto Rotate action-strip item, and the gesture layer's own
    // gating all agree on the same state instead of drifting out of sync.
    var locked by remember { mutableStateOf(false) }
    var orientationLocked by remember { mutableStateOf(false) }
    var mirrorEnabled by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity

    fun enterPictureInPicture() {
        val act = activity ?: return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
                .build()
            runCatching { act.enterPictureInPictureMode(params) }
        }
    }

    // Exiting fullscreen on back-press first (rather than collapsing the whole player) matches
    // the behavior of Xplayer-style video players.
    BackHandler(enabled = isFullscreen) { isFullscreen = false }

    // Rotate to landscape and hide the system bars while fullscreen; restore both on exit.
    LaunchedEffect(isFullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val insetsController = WindowCompat.getInsetsController(window, view)
        if (isFullscreen) {
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    // Safety net: never leave the app stuck in landscape/immersive mode if this screen is
    // dismissed (back stack pop, process changes, etc.) while still fullscreen.
    DisposableEffect(Unit) {
        onDispose {
            val window = activity?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            delay(2500)
            feedbackMessage = null
        }
    }

    // Shared quick-action icons (screenshot / GIF / trim / fullscreen toggle) — passed into
    // VideoGestureLayer's topBarContent so they sit in the same row as the lock button instead
    // of a second, independently-aligned overlay stacked on the same corner.
    val quickActions: @Composable RowScope.() -> Unit = {
        FilledTonalIconButton(
            onClick = {
                val surfaceView = playerViewRef?.videoSurfaceView as? SurfaceView
                if (surfaceView == null) {
                    feedbackMessage = "Video surface is not ready."
                } else {
                    viewModel.captureScreenshot(context, surfaceView) { result ->
                        feedbackMessage = when (result) {
                            is ScreenshotResult.Success -> "Screenshot saved."
                            is ScreenshotResult.Failure -> result.reason
                        }
                    }
                }
            },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(Icons.Filled.CameraAlt, contentDescription = "Screenshot", modifier = Modifier.size(18.dp))
        }
        FilledTonalIconButton(
            onClick = { activeSheet = ActiveSheet.GIF_DURATION },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(Icons.Filled.GifBox, contentDescription = "Create GIF", modifier = Modifier.size(18.dp))
        }
        FilledTonalIconButton(
            onClick = {
                val uri = viewModel.playbackConnection.currentMediaUri()
                if (uri != null) {
                    onOpenTrimmer(uri.toString(), state.isVideo)
                } else {
                    feedbackMessage = "Source not found."
                }
            },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(Icons.Filled.ContentCut, contentDescription = "Trim / Convert", modifier = Modifier.size(18.dp))
        }
        FilledTonalIconButton(
            onClick = { isFullscreen = !isFullscreen },
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = if (isFullscreen) "Exit full screen" else "Full screen",
                modifier = Modifier.size(18.dp)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (isFullscreen) SolidColor(Charcoal)
                else Brush.verticalGradient(listOf(Charcoal, Amber.copy(alpha = 0.15f), Charcoal))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .let { if (isFullscreen) it else it.padding(24.dp) },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isFullscreen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onCollapse) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Collapse player")
                        }
                        if (locked) {
                            Text(
                                state.currentTitle ?: "Nothing playing",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                        }
                    }
                    if (!locked) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.toggleFavoriteCurrent() }) {
                                Icon(
                                    if (state.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "Add to or remove from favorites",
                                    tint = if (state.isFavorite) Amber else LocalContentColor.current
                                )
                            }
                            // Everything else (subtitle, queue, sleep timer, bookmark, and — for
                            // video — night mode/AB-repeat/mirror/etc.) lives one tap away in
                            // MoreOptionsSheet instead of crowding this row.
                            IconButton(onClick = { activeSheet = ActiveSheet.MORE_OPTIONS }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            // Video/audio surface — called exactly once, gated only on state.isVideo (never on
            // isFullscreen). Only its Modifier changes between the two modes. Previously this
            // lived in two separate branches (one per mode), so toggling fullscreen tore down
            // one PlayerView/TextureView and built a brand new one — that surface handoff is
            // what caused the video to go black and stop rendering after entering fullscreen.
            // Keeping one persistent call site means the same surface just gets resized.
            if (state.isVideo) {
                Box(
                    modifier = if (isFullscreen) {
                        Modifier.fillMaxWidth().weight(1f)
                    } else {
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    }
                ) {
                    VideoGestureLayer(viewModel = viewModel, locked = locked, topBarContent = quickActions) {
                        VideoSurface(
                            viewModel,
                            mirrored = mirrorEnabled,
                            onPlayerViewReady = { playerViewRef = it }
                        )
                    }
                    SubtitleOverlay(positionMsProvider = { viewModel.uiState.value.positionMs })
                }
            } else if (!isFullscreen) {
                SpinningDisc(isPlaying = state.isPlaying, artworkUri = state.artworkUri)
            }

            if (!isFullscreen) {
                if (locked) {
                    // Minimal locked UI — nothing but an unlock button is reachable, matching
                    // typical Xplayer-style pocket/lap-viewing lock behavior.
                    Spacer(Modifier.height(24.dp))
                    FilledTonalIconButton(onClick = { locked = false }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = "Unlock")
                    }
                } else {
                    Spacer(Modifier.height(32.dp))

                    Text(state.currentTitle ?: "Nothing playing", style = MaterialTheme.typography.headlineLarge)
                    state.currentArtist?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

                    if (state.isVideo) {
                        Spacer(Modifier.height(12.dp))
                    }

                    Slider(
                        value = state.positionMs.toFloat(),
                        valueRange = 0f..(state.durationMs.coerceAtLeast(1L)).toFloat(),
                        onValueChange = { viewModel.seekTo(it.toLong()) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatPlaybackTime(state.positionMs), style = MaterialTheme.typography.labelMedium)
                        Text(
                            "-" + formatPlaybackTime((state.durationMs - state.positionMs).coerceAtLeast(0L)),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    // Xplayer-style transport row: lock, ±10s, prev/play/next, fullscreen — all
                    // in one row instead of stacked separately, so nothing has to guess where
                    // the "real" controls are.
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isVideo) {
                            IconButton(onClick = { locked = true }) {
                                Icon(Icons.Filled.LockOpen, contentDescription = "Lock screen")
                            }
                        } else {
                            Spacer(Modifier.width(48.dp))
                        }
                        IconButton(onClick = { viewModel.seekBy(-10_000L) }) {
                            Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds")
                        }
                        IconButton(onClick = { viewModel.skipPrevious() }) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(32.dp))
                        }
                        FilledIconButton(onClick = { viewModel.togglePlayPause() }, modifier = Modifier.size(56.dp)) {
                            Icon(
                                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Play or pause",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.skipNext() }) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Next", modifier = Modifier.size(32.dp))
                        }
                        IconButton(onClick = { viewModel.seekBy(10_000L) }) {
                            Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds")
                        }
                        if (state.isVideo) {
                            IconButton(onClick = { isFullscreen = !isFullscreen }) {
                                Icon(Icons.Filled.Fullscreen, contentDescription = "Full screen")
                            }
                        } else {
                            Spacer(Modifier.width(48.dp))
                        }
                    }
                }
            }
        }

        if (isFullscreen && state.isVideo) {
            FullscreenControlsOverlay(
                viewModel = viewModel,
                state = state,
                locked = locked,
                onToggleLock = { locked = !locked },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        feedbackMessage?.let { message ->
            FeedbackBanner(
                message,
                Modifier.align(Alignment.BottomCenter).padding(bottom = if (isFullscreen) 88.dp else 24.dp)
            )
        }
    }

    PlayerSheets(
        activeSheet = activeSheet,
        viewModel = viewModel,
        context = context,
        onDismiss = { activeSheet = ActiveSheet.NONE },
        onFeedback = { feedbackMessage = it }
    )

    if (activeSheet == ActiveSheet.MORE_OPTIONS) {
        MoreOptionsSheet(
            state = state,
            isVideo = state.isVideo,
            nightModeEnabled = videoEffectsState.nightMode,
            onToggleNightMode = { viewModel.setNightMode(!videoEffectsState.nightMode) },
            onAbRepeat = {
                if (state.abRepeat.pointAMs == null) viewModel.setRepeatPointA()
                else if (state.abRepeat.pointBMs == null) viewModel.setRepeatPointB()
                else viewModel.clearRepeatPoints()
            },
            onPopupPlay = { enterPictureInPicture() },
            mirrorEnabled = mirrorEnabled,
            onToggleMirror = { mirrorEnabled = !mirrorEnabled },
            autoRotateEnabled = !orientationLocked,
            onToggleAutoRotate = {
                orientationLocked = !orientationLocked
                activity?.requestedOrientation = if (orientationLocked) {
                    ActivityInfo.SCREEN_ORIENTATION_LOCKED
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            },
            onToggleMute = { viewModel.toggleMute() },
            backgroundPlayEnabled = customization.backgroundPlayEnabled,
            onToggleBackgroundPlay = {
                viewModel.setBackgroundPlayEnabled(!customization.backgroundPlayEnabled)
            },
            onOpenSubtitle = { activeSheet = ActiveSheet.SUBTITLE },
            onOpenQueue = { activeSheet = ActiveSheet.QUEUE },
            onOpenSleepTimer = { activeSheet = ActiveSheet.SLEEP_TIMER },
            onOpenBookmark = { activeSheet = ActiveSheet.BOOKMARK },
            onOpenEqualizer = { activeSheet = ActiveSheet.EQUALIZER },
            onOpenSpeed = { activeSheet = ActiveSheet.SPEED },
            onOpenAudioTrack = { activeSheet = ActiveSheet.AUDIO_TRACK },
            onOpenVideoEnhance = { activeSheet = ActiveSheet.VIDEO_ENHANCE },
            onOpenTrim = {
                val uri = viewModel.playbackConnection.currentMediaUri()
                if (uri != null) {
                    onOpenTrimmer(uri.toString(), state.isVideo)
                } else {
                    feedbackMessage = "Source not found."
                }
            },
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
    }
}

/** Bottom-sheet router shared by both the normal and fullscreen layouts, so sheets (Equalizer,
 * Sleep Timer, Video Enhance, etc.) stay reachable no matter which layout is active. */
@Composable
private fun PlayerSheets(
    activeSheet: ActiveSheet,
    viewModel: PlayerViewModel,
    context: android.content.Context,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    when (activeSheet) {
        ActiveSheet.EQUALIZER -> EqualizerSheet(onDismiss = onDismiss)
        ActiveSheet.SLEEP_TIMER -> SleepTimerSheet(onDismiss = onDismiss)
        ActiveSheet.BOOKMARK -> BookmarkSheet(onDismiss = onDismiss)
        ActiveSheet.SPEED -> PlaybackSpeedSheet(onDismiss = onDismiss)
        ActiveSheet.QUEUE -> QueueSheet(onDismiss = onDismiss)
        ActiveSheet.SUBTITLE -> SubtitleSheet(onDismiss = onDismiss)
        ActiveSheet.AUDIO_TRACK -> AudioTrackSheet(onDismiss = onDismiss)
        ActiveSheet.VIDEO_ENHANCE -> VideoEnhanceSheet(onDismiss = onDismiss)
        ActiveSheet.GIF_DURATION -> GifDurationSheet(
            onDismiss = onDismiss,
            onConfirm = { seconds ->
                onDismiss()
                onFeedback("Creating GIF…")
                viewModel.exportClipAsGif(context, seconds) { result ->
                    onFeedback(
                        when (result) {
                            is GifExportResult.Success -> "GIF saved (${result.frameCount} frames)"
                            is GifExportResult.Failure -> result.reason
                        }
                    )
                }
            }
        )
        ActiveSheet.NONE -> Unit
        ActiveSheet.MORE_OPTIONS -> Unit
    }
}

/** Everything that used to be scattered across a labeled icon strip and a secondary row now
 * lives here, one tap away behind the top bar's "more" button — grouped by what it's for so
 * the list reads as a menu instead of a wall of icons. */
@Composable
private fun MoreOptionsSheet(
    state: PlayerUiState,
    isVideo: Boolean,
    nightModeEnabled: Boolean,
    onToggleNightMode: () -> Unit,
    onAbRepeat: () -> Unit,
    onPopupPlay: () -> Unit,
    mirrorEnabled: Boolean,
    onToggleMirror: () -> Unit,
    autoRotateEnabled: Boolean,
    onToggleAutoRotate: () -> Unit,
    onToggleMute: () -> Unit,
    backgroundPlayEnabled: Boolean,
    onToggleBackgroundPlay: () -> Unit,
    onOpenSubtitle: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenBookmark: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAudioTrack: () -> Unit,
    onOpenVideoEnhance: () -> Unit,
    onOpenTrim: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            MoreOptionsSection("Playback") {
                if (isVideo) {
                    MoreOptionRow(Icons.Filled.ClosedCaption, "Subtitles", onClick = { onOpenSubtitle(); onDismiss() })
                }
                MoreOptionRow(Icons.Filled.QueueMusic, "View queue", onClick = { onOpenQueue(); onDismiss() })
                MoreOptionRow(
                    Icons.Filled.Bedtime, "Sleep timer",
                    active = state.sleepTimerEndAtMs != null,
                    onClick = { onOpenSleepTimer(); onDismiss() }
                )
                MoreOptionRow(Icons.Filled.BookmarkAdd, "Bookmarks", onClick = { onOpenBookmark(); onDismiss() })
                MoreOptionRow(
                    if (state.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                    "Mute", active = state.isMuted, onClick = onToggleMute
                )
                MoreOptionRow(
                    Icons.Filled.Speed, "Playback speed (${"%.2f".format(state.speed)}x)",
                    onClick = { onOpenSpeed(); onDismiss() }
                )
            }

            if (isVideo) {
                MoreOptionsSection("Video") {
                    MoreOptionRow(Icons.Filled.DarkMode, "Night mode", active = nightModeEnabled, onClick = onToggleNightMode)
                    MoreOptionRow(
                        Icons.Filled.Repeat, "A-B repeat",
                        active = state.abRepeat.pointAMs != null,
                        onClick = onAbRepeat
                    )
                    MoreOptionRow(Icons.Filled.PictureInPictureAlt, "Pop-up player", onClick = { onPopupPlay(); onDismiss() })
                    MoreOptionRow(Icons.Filled.Flip, "Mirror", active = mirrorEnabled, onClick = onToggleMirror)
                    MoreOptionRow(Icons.Filled.ScreenRotation, "Auto-rotate", active = autoRotateEnabled, onClick = onToggleAutoRotate)
                    MoreOptionRow(Icons.Filled.Headset, "Background playback", active = backgroundPlayEnabled, onClick = onToggleBackgroundPlay)
                    MoreOptionRow(Icons.Filled.Audiotrack, "Audio track", onClick = { onOpenAudioTrack(); onDismiss() })
                    MoreOptionRow(Icons.Filled.Tune, "Video adjustments", onClick = { onOpenVideoEnhance(); onDismiss() })
                } 
            }

            MoreOptionsSection("Tools") {
                MoreOptionRow(Icons.Filled.Equalizer, "Equalizer", onClick = { onOpenEqualizer(); onDismiss() })
                MoreOptionRow(Icons.Filled.ContentCut, "Trim / Convert", onClick = { onOpenTrim(); onDismiss() })
                if (!isVideo) {
                    MoreOptionRow(
                        Icons.Filled.Headset, "Background playback",
                        active = backgroundPlayEnabled, onClick = onToggleBackgroundPlay
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MoreOptionsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = Amber,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
    )
    Column(content = content)
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun MoreOptionRow(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(label) },
        leadingContent = {
            Icon(icon, contentDescription = null, tint = if (active) Amber else LocalContentColor.current)
        },
        trailingContent = if (active) {
            { Icon(Icons.Filled.Check, contentDescription = "On", tint = Amber) }
        } else null
    )
}

/** Xplayer-style fullscreen control bar: seek bar + elapsed/remaining time + transport controls,
 * drawn as a scrim overlay along the bottom edge of the video instead of a fixed-position Column
 * below it — this is what keeps the video itself edge-to-edge while fullscreen. */
@Composable
private fun FullscreenControlsOverlay(
    viewModel: PlayerViewModel,
    state: PlayerUiState,
    locked: Boolean,
    onToggleLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        if (locked) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onToggleLock) {
                    Icon(Icons.Filled.Lock, contentDescription = "Unlock", tint = Color.White)
                }
            }
            return@Column
        }
        Slider(
            value = state.positionMs.toFloat(),
            valueRange = 0f..(state.durationMs.coerceAtLeast(1L)).toFloat(),
            onValueChange = { viewModel.seekTo(it.toLong()) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(formatPlaybackTime(state.positionMs), color = Color.White, style = MaterialTheme.typography.labelMedium)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onToggleLock) {
                    Icon(Icons.Filled.LockOpen, contentDescription = "Lock screen", tint = Color.White)
                }
                IconButton(onClick = { viewModel.skipPrevious() }) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                }
                FilledIconButton(onClick = { viewModel.togglePlayPause() }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play or pause"
                    )
                }
                IconButton(onClick = { viewModel.skipNext() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = Color.White)
                }
            }

            Text(formatPlaybackTime(state.durationMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/** Small floating message banner (e.g. "Screenshot saved.") — used by both the normal and
 * fullscreen layouts so feedback styling stays identical in either mode. */
@Composable
private fun FeedbackBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(24.dp)),
        color = Charcoal.copy(alpha = 0.95f)
    ) {
        Text(message, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
    }
}

@Composable
private fun VideoSurface(
    viewModel: PlayerViewModel,
    mirrored: Boolean = false,
    onPlayerViewReady: (PlayerView) -> Unit = {}
) {
    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(scaleX = if (mirrored) -1f else 1f)
            .background(Charcoal),
        factory = { ctx ->
            // Inflated from XML (not PlayerView(ctx) directly) so surface_type=texture_view
            // takes effect — see the comment in view_player_texture.xml for why this matters.
            (android.view.LayoutInflater.from(ctx)
                .inflate(com.rafi.cyroplayer.R.layout.view_player_texture, null) as PlayerView).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                useController = false // our own custom controls below handle play/pause/seek
                player = viewModel.playbackConnection.rawController()
                onPlayerViewReady(this)
            }
        },
        update = { it.player = viewModel.playbackConnection.rawController() }
    )
}

@Composable
private fun SpinningDisc(isPlaying: Boolean, artworkUri: String?) {
    val transition = rememberInfiniteTransition(label = "disc")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle"
    )
    Box(
        modifier = Modifier
            .size(220.dp)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Amber, Charcoal)))
            .rotate(if (isPlaying) angle else 0f),
        contentAlignment = Alignment.Center
    ) {
        if (artworkUri != null) {
            AsyncImage(
                model = artworkUri,
                contentDescription = null,
                modifier = Modifier.size(220.dp).clip(CircleShape)
            )
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(Charcoal))
    }
}

/** Quick picker for how many seconds (from the current position) to turn into a GIF. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun GifDurationSheet(onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(20.dp).padding(bottom = 24.dp)) {
            Text("GIF duration", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Starts at the current position",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(3, 5, 8).forEach { seconds ->
                    FilledTonalButton(onClick = { onConfirm(seconds) }) {
                        Text("${seconds}s")
                    }
                }
            }
        }
    }
}
