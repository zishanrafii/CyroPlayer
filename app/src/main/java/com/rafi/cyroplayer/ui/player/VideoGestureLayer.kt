package com.rafi.cyroplayer.ui.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 3f

/**
 * Wraps the video surface with touch gestures modeled after familiar video players:
 * left-half vertical drag = brightness, right-half vertical drag = volume, mostly-horizontal
 * drag = seek preview, double-tap left/right = ±10s (center = play/pause), pinch = zoom.
 *
 * [locked] is hoisted up to the caller (NowPlayingScreen) rather than owned here — the lock
 * toggle button itself lives in the bottom transport row alongside the other Xplayer-style
 * controls, so there's exactly one place that owns "is the screen locked" instead of this
 * layer and the screen disagreeing about it. When locked, every gesture below is disabled and
 * [topBarContent] (screenshot/GIF/trim/fullscreen icons) is hidden — only the lock button
 * itself, drawn by the caller, stays reachable.
 */
@Composable
fun VideoGestureLayer(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    // Extra icons (screenshot/GIF/trim/fullscreen, etc.) that callers want in a top row over
    // the video — passed in rather than drawn as a second independently-aligned Box, which is
    // what previously caused controls to overlap in the same corner.
    topBarContent: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var zoom by remember { mutableFloatStateOf(1f) }
    var brightnessFeedback by remember { mutableStateOf<Float?>(null) }
    var volumeFeedback by remember { mutableStateOf<Float?>(null) }
    var seekFeedbackMs by remember { mutableStateOf<Long?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = zoom, scaleY = zoom)
                .let { base ->
                    if (locked) base else base
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { offset ->
                                    val third = size.width / 3f
                                    when {
                                        offset.x < third -> {
                                            seekFeedbackMs = -10_000L
                                            viewModel.seekBy(-10_000L)
                                        }
                                        offset.x > third * 2 -> {
                                            seekFeedbackMs = 10_000L
                                            viewModel.seekBy(10_000L)
                                        }
                                        else -> viewModel.togglePlayPause()
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, gestureZoom, _ ->
                                zoom = (zoom * gestureZoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            }
                        }
                        .pointerInput(Unit) {
                            var dragStartX = 0f
                            var isBrightnessDrag = false
                            var isVolumeDrag = false
                            var isSeekDrag = false
                            var seekAccumulatorMs = 0L

                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragStartX = offset.x
                                    isBrightnessDrag = false
                                    isVolumeDrag = false
                                    isSeekDrag = false
                                    seekAccumulatorMs = 0L
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val width = size.width.toFloat()
                                    val horizontalGesture = abs(dragAmount.x) > abs(dragAmount.y) * 1.5f

                                    when {
                                        isSeekDrag || (!isBrightnessDrag && !isVolumeDrag && horizontalGesture) -> {
                                            isSeekDrag = true
                                            // Roughly 250ms of seek per pixel dragged — coarse but predictable.
                                            seekAccumulatorMs += (dragAmount.x * 250).toLong()
                                            seekFeedbackMs = seekAccumulatorMs
                                        }
                                        dragStartX < width / 2f -> {
                                            isBrightnessDrag = true
                                            activity?.window?.let { window ->
                                                val attrs = window.attributes
                                                val current =
                                                    if (attrs.screenBrightness in 0f..1f) attrs.screenBrightness else 0.5f
                                                val next = (current - dragAmount.y / 1000f).coerceIn(0.02f, 1f)
                                                attrs.screenBrightness = next
                                                window.attributes = attrs
                                                brightnessFeedback = next
                                            }
                                        }
                                        else -> {
                                            isVolumeDrag = true
                                            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                            val deltaSteps = (-dragAmount.y / 40f).toInt()
                                            val next = (current + deltaSteps).coerceIn(0, maxVolume)
                                            if (next != current) {
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                            }
                                            volumeFeedback = next.toFloat() / maxVolume
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (isSeekDrag && seekAccumulatorMs != 0L) viewModel.seekBy(seekAccumulatorMs)
                                    brightnessFeedback = null
                                    volumeFeedback = null
                                    seekFeedbackMs = null
                                }
                            )
                        }
                }
        ) {
            content()
        }

        if (!locked) {
            brightnessFeedback?.let { GestureFeedback("Brightness ${(it * 100).roundToInt()}%", Alignment.CenterStart) }
            volumeFeedback?.let { GestureFeedback("Volume ${(it * 100).roundToInt()}%", Alignment.CenterEnd) }
            seekFeedbackMs?.let {
                val sign = if (it >= 0) "+" else ""
                GestureFeedback("$sign${it / 1000}s", Alignment.Center)
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                topBarContent()
            }
        }
    }
}

@Composable
private fun GestureFeedback(text: String, alignment: Alignment) {
    AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Box(
                modifier = Modifier
                    .align(alignment)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(text, color = Color.White)
            }
        }
    }
}
