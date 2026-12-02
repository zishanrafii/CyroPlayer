package com.rafi.cyroplayer.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class EqualizerBand(
    val index: Int,
    val frequencyHz: Int,
    val minLevelMillibel: Int,
    val maxLevelMillibel: Int,
    val levelMillibel: Int
)

data class AudioEffectsState(
    val ready: Boolean = false,
    val equalizerEnabled: Boolean = false,
    val bands: List<EqualizerBand> = emptyList(),
    val presets: List<String> = emptyList(),
    val currentPresetIndex: Short = -1,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Int = 0,      // 0-1000
    val virtualizerEnabled: Boolean = false,
    val virtualizerStrength: Int = 0,    // 0-1000
    val reverbPreset: Short = PresetReverb.PRESET_NONE,
    val volumeBoostMillibel: Int = 0     // extra gain via LoudnessEnhancer, 0-2000
)

/**
 * Owns the real audio-effect chain (android.media.audiofx), attached to whichever
 * ExoPlayer instance is currently alive inside PlaybackService. The audio session id is
 * assigned once at player creation and stays stable for that player's lifetime, so a
 * single attach() right after building the player is enough.
 *
 * This is a Hilt singleton shared by the service (which calls attach/detach) and the UI
 * (which calls the setters below) — safe because everything runs in one process.
 */
@Singleton
class AudioEffectsController @Inject constructor() {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var presetReverb: PresetReverb? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    fun attach(audioSessionId: Int) {
        detach()
        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = false }
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = false }
            virtualizer = Virtualizer(0, audioSessionId).apply { enabled = false }
            presetReverb = PresetReverb(0, audioSessionId).apply { enabled = false }
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply { enabled = false }
        }.onFailure {
            // Some emulators / OEM audio stacks refuse extra effect engines — app still
            // works, just without DSP controls.
            _state.value = AudioEffectsState(ready = false)
            return
        }

        val eq = equalizer ?: return
        val range = eq.bandLevelRange
        val bands = (0 until eq.numberOfBands).map { i ->
            val idx = i.toShort()
            EqualizerBand(
                index = i,
                frequencyHz = eq.getCenterFreq(idx) / 1000,
                minLevelMillibel = range[0].toInt(),
                maxLevelMillibel = range[1].toInt(),
                levelMillibel = eq.getBandLevel(idx).toInt()
            )
        }
        val presets = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
        _state.value = AudioEffectsState(ready = true, bands = bands, presets = presets)
    }

    fun detach() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { presetReverb?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null; bassBoost = null; virtualizer = null
        presetReverb = null; loudnessEnhancer = null
        _state.value = AudioEffectsState()
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        _state.value = _state.value.copy(equalizerEnabled = enabled)
    }

    fun setBandLevel(bandIndex: Int, levelMillibel: Int) {
        runCatching { equalizer?.setBandLevel(bandIndex.toShort(), levelMillibel.toShort()) }
        _state.value = _state.value.copy(
            bands = _state.value.bands.map {
                if (it.index == bandIndex) it.copy(levelMillibel = levelMillibel) else it
            },
            currentPresetIndex = -1 // manual tweak breaks out of "preset" mode
        )
    }

    fun applyPreset(presetIndex: Short) {
        val eq = equalizer ?: return
        runCatching { eq.usePreset(presetIndex) } .onSuccess {
            val bands = _state.value.bands.map {
                it.copy(levelMillibel = eq.getBandLevel(it.index.toShort()).toInt())
            }
            _state.value = _state.value.copy(bands = bands, currentPresetIndex = presetIndex)
        }
    }

    fun setBassBoost(enabled: Boolean, strength: Int) {
        runCatching {
            bassBoost?.enabled = enabled
            bassBoost?.setStrength(strength.coerceIn(0, 1000).toShort())
        }
        _state.value = _state.value.copy(bassBoostEnabled = enabled, bassBoostStrength = strength)
    }

    fun setVirtualizer(enabled: Boolean, strength: Int) {
        runCatching {
            virtualizer?.enabled = enabled
            virtualizer?.setStrength(strength.coerceIn(0, 1000).toShort())
        }
        _state.value = _state.value.copy(virtualizerEnabled = enabled, virtualizerStrength = strength)
    }

    /** [preset] should be one of PresetReverb.PRESET_* constants. PRESET_NONE turns it off. */
    fun setReverbPreset(preset: Short) {
        runCatching {
            presetReverb?.enabled = preset != PresetReverb.PRESET_NONE
            presetReverb?.preset = preset
        }
        _state.value = _state.value.copy(reverbPreset = preset)
    }

    /** [extraMillibel] is additional loudness on top of normal volume, 0-2000 (0-20dB). */
    fun setVolumeBoost(extraMillibel: Int) {
        val clamped = extraMillibel.coerceIn(0, 2000)
        runCatching {
            loudnessEnhancer?.enabled = clamped > 0
            loudnessEnhancer?.setTargetGain(clamped)
        }
        _state.value = _state.value.copy(volumeBoostMillibel = clamped)
    }
}
