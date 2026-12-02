package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.ui.player.PlayerViewModel

/**
 * Real-time video color adjustment. Kept intentionally simple (brightness, contrast, and a
 * red/green/blue balance that doubles as a rough warm/cool "temperature" control) since the
 * underlying Media3 effects pipeline is still evolving — see VideoEffectsController for why
 * hue/gamma/sharpness/HDR-tone-mapping controls aren't here yet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEnhanceSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val effects by viewModel.videoEffectsState.collectAsState()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Video adjustments", style = MaterialTheme.typography.titleLarge)
                Switch(
                    checked = effects.enabled,
                    onCheckedChange = { viewModel.setVideoEffectsEnabled(it) },
                    enabled = effects.supported
                )
            }

            if (!effects.supported) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Real-time video effects are not supported on this device.",
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            Spacer(Modifier.height(16.dp))
            Text("Brightness")
            Slider(
                value = effects.brightness,
                valueRange = -1f..1f,
                enabled = effects.enabled,
                onValueChange = { viewModel.setVideoBrightness(it) }
            )

            Spacer(Modifier.height(8.dp))
            Text("Contrast")
            Slider(
                value = effects.contrast,
                valueRange = -1f..1f,
                enabled = effects.enabled,
                onValueChange = { viewModel.setVideoContrast(it) }
            )

            Spacer(Modifier.height(16.dp))
            Text("Color balance (RGB)", style = MaterialTheme.typography.titleMedium)

            Text("Red")
            Slider(
                value = effects.redScale,
                valueRange = 0f..2f,
                enabled = effects.enabled,
                onValueChange = { viewModel.setVideoRgb(it, effects.greenScale, effects.blueScale) }
            )
            Text("Green")
            Slider(
                value = effects.greenScale,
                valueRange = 0f..2f,
                enabled = effects.enabled,
                onValueChange = { viewModel.setVideoRgb(effects.redScale, it, effects.blueScale) }
            )
            Text("Blue — lower for warmer tones, higher for cooler tones")
            Slider(
                value = effects.blueScale,
                valueRange = 0f..2f,
                enabled = effects.enabled,
                onValueChange = { viewModel.setVideoRgb(effects.redScale, effects.greenScale, it) }
            )

            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { viewModel.resetVideoEffects() }) {
                Text("Reset")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
