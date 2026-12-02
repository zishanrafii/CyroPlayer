package com.rafi.cyroplayer.ui.components

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.domain.model.SubtitlePosition
import com.rafi.cyroplayer.ui.player.PlayerViewModel

private val subtitleColorOptions = listOf(
    "White" to Color.White,
    "Yellow" to Color(0xFFFFEB3B),
    "Green" to Color(0xFF4CAF50),
    "Black" to Color.Black
)

/** Load an external subtitle file and tune how it looks / when it appears. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSheet(
    onDismiss: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val subtitleState by viewModel.subtitleState.collectAsState()
    val style = subtitleState.style

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
        } ?: uri.lastPathSegment ?: "subtitle"
        viewModel.loadSubtitle(uri, name)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("Subtitles", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))

            if (subtitleState.fileName != null) {
                Text("Loaded: ${subtitleState.fileName} (${subtitleState.cues.size} lines)")
                Spacer(Modifier.height(8.dp))
            }
            subtitleState.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { filePicker.launch(arrayOf("*/*")) }) {
                    Text("Choose subtitle file (.srt/.vtt/.ass)")
                }
            }

            if (subtitleState.fileName != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.clearSubtitle() }) {
                    Text("Turn subtitles off")
                }
            }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Enable subtitles", style = MaterialTheme.typography.titleMedium)
                Switch(checked = style.enabled, onCheckedChange = { viewModel.setSubtitleEnabled(it) })
            }

            Spacer(Modifier.height(12.dp))
            Text("Size: ${"%.1f".format(style.sizeScale)}x")
            Slider(
                value = style.sizeScale,
                valueRange = 0.5f..2f,
                onValueChange = { viewModel.setSubtitleSizeScale(it) }
            )

            Spacer(Modifier.height(8.dp))
            Text("Delay (to adjust sync): ${style.delayMs} ms")
            Slider(
                value = style.delayMs.toFloat(),
                valueRange = -5000f..5000f,
                onValueChange = { viewModel.setSubtitleDelayMs(it.toLong()) }
            )
            Text(
                "Positive values show subtitles later; negative values show them earlier.",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(16.dp))
            Text("Text color", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                subtitleColorOptions.forEach { (label, color) ->
                    FilterChip(
                        selected = style.textColor == color,
                        onClick = { viewModel.setSubtitleTextColor(color) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Background opacity: ${(style.backgroundAlpha * 100).toInt()}%")
            Slider(
                value = style.backgroundAlpha,
                valueRange = 0f..1f,
                onValueChange = { viewModel.setSubtitleBackgroundAlpha(it) }
            )

            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Shadow")
                Switch(checked = style.hasShadow, onCheckedChange = { viewModel.setSubtitleShadow(it) })
            }

            Spacer(Modifier.height(12.dp))
            Text("Position", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    SubtitlePosition.TOP to "Top",
                    SubtitlePosition.MIDDLE to "Middle",
                    SubtitlePosition.BOTTOM to "Bottom"
                ).forEach { (position, label) ->
                    FilterChip(
                        selected = style.position == position,
                        onClick = { viewModel.setSubtitlePosition(position) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}
