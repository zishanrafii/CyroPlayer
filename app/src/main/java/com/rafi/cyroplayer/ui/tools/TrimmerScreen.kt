package com.rafi.cyroplayer.ui.tools

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.playback.ConversionTarget
import com.rafi.cyroplayer.playback.MediaTransformerController
import com.rafi.cyroplayer.playback.TransformProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import javax.inject.Inject

@HiltViewModel
class TrimmerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val transformerController: MediaTransformerController
) : ViewModel() {

    val mediaUri: Uri = Uri.parse(
        URLDecoder.decode(savedStateHandle.get<String>("mediaUri") ?: "", "UTF-8")
    )
    val isVideo: Boolean = savedStateHandle.get<String>("isVideo")?.toBooleanStrictOrNull() ?: true

    var durationMs by mutableStateOf(0L)
        private set
    var range by mutableStateOf(0f..0f)
    var target by mutableStateOf(if (isVideo) ConversionTarget.TRIM_ONLY else ConversionTarget.TRIM_ONLY)
    var progress by mutableStateOf<TransformProgress?>(null)
        private set

    fun loadDuration(context: android.content.Context) {
        viewModelScope.launch {
            val duration = withContext(Dispatchers.IO) {
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(context, mediaUri)
                    val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    retriever.release()
                    ms
                }.getOrDefault(0L)
            }
            durationMs = duration
            range = 0f..duration.toFloat()
        }
    }

    fun start(context: android.content.Context) {
        progress = TransformProgress.Running(0)
        transformerController.trimAndConvert(
            sourceUri = mediaUri,
            startMs = range.start.toLong(),
            endMs = range.endInclusive.toLong(),
            target = target,
            onUpdate = { progress = it }
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TrimmerScreen(
    onBack: () -> Unit,
    viewModel: TrimmerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.loadDuration(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isVideo) "Video Trim / Convert" else "Audio Trim / Convert") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (viewModel.durationMs <= 0L) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text("Reading duration…", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text("Trim range", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${formatMs(viewModel.range.start.toLong())} — ${formatMs(viewModel.range.endInclusive.toLong())} " +
                        "(Total: ${formatMs(viewModel.durationMs)})",
                    style = MaterialTheme.typography.bodyMedium
                )
                RangeSlider(
                    value = viewModel.range,
                    onValueChange = { viewModel.range = it },
                    valueRange = 0f..viewModel.durationMs.toFloat(),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Format", style = MaterialTheme.typography.titleMedium)
                ConversionOption(
                    label = "Trim only (keep original codec)",
                    selected = viewModel.target == ConversionTarget.TRIM_ONLY,
                    onClick = { viewModel.target = ConversionTarget.TRIM_ONLY }
                )
                if (viewModel.isVideo) {
                    ConversionOption(
                        label = "Convert to MP4 (H.264 / AAC)",
                        selected = viewModel.target == ConversionTarget.MP4_H264_AAC,
                        onClick = { viewModel.target = ConversionTarget.MP4_H264_AAC }
                    )
                    ConversionOption(
                        label = "Extract audio only (M4A)",
                        selected = viewModel.target == ConversionTarget.AUDIO_ONLY_AAC,
                        onClick = { viewModel.target = ConversionTarget.AUDIO_ONLY_AAC }
                    )
                } else {
                    ConversionOption(
                        label = "Convert to AAC (M4A)",
                        selected = viewModel.target == ConversionTarget.MP4_H264_AAC,
                        onClick = { viewModel.target = ConversionTarget.MP4_H264_AAC }
                    )
                }

                Button(
                    onClick = { viewModel.start(context) },
                    enabled = viewModel.progress !is TransformProgress.Running,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.ContentCut, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start process")
                }

                when (val p = viewModel.progress) {
                    is TransformProgress.Running -> {
                        LinearProgressIndicator(
                            progress = p.percent / 100f,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Processing… ${p.percent}%", style = MaterialTheme.typography.bodyMedium)
                    }
                    is TransformProgress.Success -> Text(
                        "Done! Saved to your gallery.",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    is TransformProgress.Failure -> Text(
                        "Failed: ${p.reason}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    null -> {}
                }
            }
        }
    }
}

@Composable
private fun ConversionOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatMs(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
