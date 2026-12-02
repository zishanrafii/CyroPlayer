package com.rafi.cyroplayer.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.ui.player.PlayerViewModel

/** Lets the user pick between multiple audio tracks embedded in the current video (dual audio, etc). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTrackSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(20.dp)) {
            Text("Audio track", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))

            if (state.audioTracks.isEmpty()) {
                Text(
                    "No alternate audio tracks were found in this video.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                state.audioTracks.forEach { track ->
                    ListItem(
                        headlineContent = { Text(track.label) },
                        trailingContent = {
                            RadioButton(
                                selected = track.isSelected,
                                onClick = {
                                    viewModel.selectAudioTrack(track)
                                    onDismiss()
                                }
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
