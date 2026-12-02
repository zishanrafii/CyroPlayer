package com.rafi.cyroplayer.playback

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.rafi.cyroplayer.data.subtitle.SubtitleParser
import com.rafi.cyroplayer.domain.model.SubtitleCue
import com.rafi.cyroplayer.domain.model.SubtitlePosition
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class SubtitleStyle(
    val enabled: Boolean = true,
    val sizeScale: Float = 1f,          // 0.5x - 2x
    val textColor: Color = Color.White,
    val backgroundColor: Color = Color.Black,
    val backgroundAlpha: Float = 0.6f,  // 0 = transparent, 1 = solid
    val hasShadow: Boolean = true,
    val position: SubtitlePosition = SubtitlePosition.BOTTOM,
    val delayMs: Long = 0L              // positive = subtitles appear later than audio
)

data class SubtitleState(
    val fileName: String? = null,
    val cues: List<SubtitleCue> = emptyList(),
    val style: SubtitleStyle = SubtitleStyle(),
    val error: String? = null
)

/**
 * Owns loaded subtitle cues and styling. Not tied to any single MediaItem on purpose —
 * subtitles are cleared explicitly (on media transition) rather than auto-detected, since
 * this app has no online subtitle lookup; the user always picks the file themselves.
 */
@Singleton
class SubtitleController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _state = MutableStateFlow(SubtitleState())
    val state: StateFlow<SubtitleState> = _state.asStateFlow()

    suspend fun loadFromUri(uri: Uri, displayName: String) {
        runCatching {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                    ?: error("Could not open the file.")
            }
            val cues = withContext(Dispatchers.Default) { SubtitleParser.parse(displayName, text) }
            _state.value = _state.value.copy(fileName = displayName, cues = cues, error = null)
        }.onFailure { e ->
            _state.value = _state.value.copy(error = e.message ?: "Could not load subtitles.")
        }
    }

    fun clear() {
        _state.value = SubtitleState()
    }

    /** Called on track transition — old cues don't apply to a different video. */
    fun onMediaChanged() {
        if (_state.value.cues.isNotEmpty()) clear()
    }

    fun activeCueText(positionMs: Long): String? {
        val s = _state.value
        if (!s.style.enabled || s.cues.isEmpty()) return null
        val adjusted = positionMs - s.style.delayMs
        return s.cues.firstOrNull { adjusted in it.startMs..it.endMs }?.text
    }

    fun setEnabled(enabled: Boolean) = updateStyle { copy(enabled = enabled) }
    fun setSizeScale(scale: Float) = updateStyle { copy(sizeScale = scale.coerceIn(0.5f, 2f)) }
    fun setTextColor(color: Color) = updateStyle { copy(textColor = color) }
    fun setBackgroundColor(color: Color) = updateStyle { copy(backgroundColor = color) }
    fun setBackgroundAlpha(alpha: Float) = updateStyle { copy(backgroundAlpha = alpha.coerceIn(0f, 1f)) }
    fun setShadow(enabled: Boolean) = updateStyle { copy(hasShadow = enabled) }
    fun setPosition(position: SubtitlePosition) = updateStyle { copy(position = position) }
    fun setDelayMs(delayMs: Long) = updateStyle { copy(delayMs = delayMs) }

    private inline fun updateStyle(transform: SubtitleStyle.() -> SubtitleStyle) {
        _state.value = _state.value.copy(style = _state.value.style.transform())
    }
}
