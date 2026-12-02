package com.rafi.cyroplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.RgbAdjustment
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class VideoEffectsState(
    val supported: Boolean = true,
    val enabled: Boolean = false,
    val brightness: Float = 0f,     // -1f (black) .. +1f (white), 0 = no change
    val contrast: Float = 0f,       // -1f .. +1f, 0 = no change
    val redScale: Float = 1f,       // 0f .. 2f — also doubles as a rough "color temperature" bias
    val greenScale: Float = 1f,
    val blueScale: Float = 1f,
    /** Xplayer-style "Night Mode" quick toggle: dims the image and warms the color balance
     *  (less blue) on top of whatever manual brightness/contrast/RGB the user has set. */
    val nightMode: Boolean = false
)

/**
 * Applies real-time GPU video effects (brightness/contrast/RGB balance) via
 * ExoPlayer.setVideoEffects — the Media3 video-effects pipeline. This is opt-in and
 * defensive: some devices/layouts have known issues with this pipeline (black frames,
 * texture crashes on release), so it's wrapped in runCatching throughout and always
 * cleared before the player releases.
 *
 * Advanced controls from the original wishlist — hue, gamma, sharpness, a dedicated color
 * temperature slider, HDR tone-mapping toggle, and preset filters — aren't included yet;
 * they need either a newer media3-effect version (HslAdjustment) or custom GLSL shaders.
 */
@Singleton
@OptIn(UnstableApi::class)
class VideoEffectsController @Inject constructor() {

    private var player: ExoPlayer? = null

    // The Media3 effects pipeline (DefaultVideoFrameProcessor -> Presentation) sizes its final
    // output stage to the actual output surface's dimensions. If setVideoEffects() is called
    // before that surface has been measured/laid out (width/height still -1, e.g. right when
    // the player is created or right when a fresh PlayerView/SurfaceView is attached), it fails
    // with "VideoFrameProcessingException: width -1 must be positive" at
    // Presentation.createForWidthAndHeight. So real (positive) dimensions must be confirmed via
    // Player.Listener.onSurfaceSizeChanged before effects are ever applied.
    private var surfaceReady = false

    private val _state = MutableStateFlow(VideoEffectsState())
    val state: StateFlow<VideoEffectsState> = _state.asStateFlow()

    private val surfaceListener = object : Player.Listener {
        override fun onSurfaceSizeChanged(width: Int, height: Int) {
            val wasReady = surfaceReady
            surfaceReady = width > 0 && height > 0
            // The surface just became valid (or was re-attached) — (re)apply whatever effects
            // state is pending now that it's actually safe to.
            if (surfaceReady && !wasReady) applyToPlayer()
            // Surface went away (e.g. detached between screens) — don't try to apply again
            // until it's confirmed valid once more.
        }
    }

    fun attach(exoPlayer: ExoPlayer) {
        player?.removeListener(surfaceListener)
        player = exoPlayer
        surfaceReady = false
        exoPlayer.addListener(surfaceListener)
        applyToPlayer()
    }

    fun detach() {
        runCatching { player?.setVideoEffects(emptyList()) }
        player?.removeListener(surfaceListener)
        player = null
        surfaceReady = false
    }

    fun setEnabled(enabled: Boolean) = update { copy(enabled = enabled) }
    fun setBrightness(value: Float) = update { copy(brightness = value.coerceIn(-1f, 1f)) }
    fun setContrast(value: Float) = update { copy(contrast = value.coerceIn(-1f, 1f)) }
    fun setRgb(red: Float, green: Float, blue: Float) = update {
        copy(
            redScale = red.coerceIn(0f, 2f),
            greenScale = green.coerceIn(0f, 2f),
            blueScale = blue.coerceIn(0f, 2f)
        )
    }

    fun reset() = update {
        VideoEffectsState(supported = supported, enabled = enabled)
    }

    /** Xplayer-style one-tap Night Mode. Layers a dim + warm preset on top of whatever manual
     * brightness/contrast/RGB is already set, and forces the effects pipeline on so it works
     * even if the user never opened the manual Enhance sheet. */
    fun setNightMode(enabled: Boolean) = update {
        copy(nightMode = enabled, enabled = if (enabled) true else this.enabled)
    }

    private inline fun update(transform: VideoEffectsState.() -> VideoEffectsState) {
        _state.value = _state.value.transform()
        applyToPlayer()
    }

    private fun applyToPlayer() {
        val p = player ?: return
        val s = _state.value
        runCatching {
            if (!s.enabled) {
                // Clearing effects is always safe, even before the surface is ready.
                p.setVideoEffects(emptyList())
                return
            }
            if (!surfaceReady) {
                // Effects are wanted but the output surface isn't measured yet — do nothing now.
                // onSurfaceSizeChanged will call applyToPlayer() again once it's safe.
                return
            }
            val nightBrightness = if (s.nightMode) (s.brightness - 0.25f).coerceIn(-1f, 1f) else s.brightness
            val nightGreen = if (s.nightMode) (s.greenScale * 0.92f).coerceIn(0f, 2f) else s.greenScale
            val nightBlue = if (s.nightMode) (s.blueScale * 0.75f).coerceIn(0f, 2f) else s.blueScale
            val effects = buildList {
                add(Brightness(nightBrightness))
                add(Contrast(s.contrast))
                add(RgbAdjustment.Builder()
                    .setRedScale(s.redScale)
                    .setGreenScale(nightGreen)
                    .setBlueScale(nightBlue)
                    .build())
            }
            p.setVideoEffects(effects)
        }.onFailure {
            // Device/layout doesn't support the effects pipeline — fall back to plain playback
            // rather than crash or show a black frame.
            _state.value = _state.value.copy(supported = false, enabled = false)
            runCatching { p.setVideoEffects(emptyList()) }
        }
    }
}
