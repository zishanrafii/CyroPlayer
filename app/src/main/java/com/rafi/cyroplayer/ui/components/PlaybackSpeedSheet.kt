package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.ui.player.PlayerViewModel

private val speedPresets = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)

/** Speed 0.25x-4x with independent pitch control (unlock "lock pitch" to keep voice natural). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var lockPitch by remember { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(20.dp)) {
            Text("Playback speed", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))

            Text("${"%.2f".format(state.speed)}x", style = MaterialTheme.typography.headlineMedium)
            Slider(
                value = state.speed,
                valueRange = 0.25f..4f,
                onValueChange = { newSpeed ->
                    viewModel.setPlaybackSpeed(newSpeed, if (lockPitch) 1f else newSpeed)
                }
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                items(speedPresets) { speed ->
                    FilterChip(
                        selected = state.speed == speed,
                        onClick = { viewModel.setPlaybackSpeed(speed, if (lockPitch) 1f else speed) },
                        label = { Text("${speed}x") }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text("Lock pitch", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "When enabled, voices keep their natural pitch as playback speed changes.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = lockPitch,
                    onCheckedChange = { checked ->
                        lockPitch = checked
                        viewModel.setPlaybackSpeed(state.speed, if (checked) 1f else state.speed)
                    }
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
