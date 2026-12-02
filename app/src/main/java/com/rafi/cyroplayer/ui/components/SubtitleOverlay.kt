package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.domain.model.SubtitlePosition
import com.rafi.cyroplayer.ui.player.PlayerViewModel
import kotlinx.coroutines.delay

/**
 * Ticks independently of the main position flow (subtitles need finer granularity than the
 * 250ms playback ticker to feel in-sync) and draws whatever cue is active right now, styled
 * per the user's SubtitleStyle preferences, positioned top/middle/bottom over the video.
 */
@Composable
fun SubtitleOverlay(
    positionMsProvider: () -> Long,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val subtitleState by viewModel.subtitleState.collectAsState()
    val style = subtitleState.style
    if (!style.enabled || subtitleState.cues.isEmpty()) return

    val activeText by produceState<String?>(initialValue = null, subtitleState) {
        while (true) {
            value = viewModel.activeSubtitleText(positionMsProvider())
            delay(80)
        }
    }

    val text = activeText ?: return

    val alignment = when (style.position) {
        SubtitlePosition.TOP -> Alignment.TopCenter
        SubtitlePosition.MIDDLE -> Alignment.Center
        SubtitlePosition.BOTTOM -> Alignment.BottomCenter
    }

    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = alignment) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(style.backgroundColor.copy(alpha = style.backgroundAlpha))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = text,
                color = style.textColor,
                fontSize = (18 * style.sizeScale).sp,
                textAlign = TextAlign.Center,
                style = LocalTextStyle.current.copy(
                    shadow = if (style.hasShadow) Shadow(color = Color.Black, blurRadius = 6f) else null
                )
            )
        }
    }
}
