package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.ui.player.PlayerViewModel
import kotlin.math.roundToInt

private val presetsMinutes = listOf(5, 10, 15, 30, 45, 60, 90)

/** Pauses playback after a chosen duration — either a quick preset or a custom slider value. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var customMinutes by remember { mutableStateOf(20f) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(20.dp)) {
            Text("Sleep timer", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))

            if (state.sleepTimerEndAtMs != null) {
                val remainingMin = ((state.sleepTimerEndAtMs!! - System.currentTimeMillis()) / 60_000L)
                    .coerceAtLeast(0)
                Text("Timer is on — playback will stop in about ${remainingMin} minutes.")
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = {
                    viewModel.cancelSleepTimer()
                    onDismiss()
                }) { Text("Cancel timer") }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))
            }

            Text("Quick select", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            FlowRowMinutes(presetsMinutes) { minutes ->
                viewModel.setSleepTimer(minutes)
                onDismiss()
            }

            Spacer(Modifier.height(20.dp))
            Text("Custom: ${customMinutes.roundToInt()} minutes", style = MaterialTheme.typography.titleMedium)
            Slider(
                value = customMinutes,
                valueRange = 1f..180f,
                onValueChange = { customMinutes = it }
            )
            Button(
                onClick = {
                    viewModel.setSleepTimer(customMinutes.roundToInt())
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Start timer") }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FlowRowMinutes(minutes: List<Int>, onPick: (Int) -> Unit) {
    // Simple wrap-friendly grid using two rows since FlowRow isn't in this Compose BOM.
    val rows = minutes.chunked((minutes.size + 1) / 2)
    Column {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                row.forEach { min ->
                    AssistChip(
                        onClick = { onPick(min) },
                        label = { Text("$min minutes") }
                    )
                }
            }
        }
    }
}
