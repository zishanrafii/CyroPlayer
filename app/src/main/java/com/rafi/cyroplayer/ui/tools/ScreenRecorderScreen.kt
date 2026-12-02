package com.rafi.cyroplayer.ui.tools

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.recorder.RecordingPhase
import com.rafi.cyroplayer.recorder.ScreenRecorderController
import com.rafi.cyroplayer.recorder.ScreenRecorderService
import com.rafi.cyroplayer.recorder.ScreenRecorderUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ScreenRecorderViewModel @Inject constructor(
    private val controller: ScreenRecorderController
) : ViewModel() {

    val state: StateFlow<ScreenRecorderUiState> = controller.state.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), ScreenRecorderUiState()
    )

    var includeMic by mutableStateOf(false)

    fun start(context: Context, resultCode: Int, data: Intent) {
        val intent = Intent(context, ScreenRecorderService::class.java).apply {
            action = ScreenRecorderService.ACTION_START
            putExtra(ScreenRecorderService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenRecorderService.EXTRA_RESULT_DATA, data)
            putExtra(ScreenRecorderService.EXTRA_INCLUDE_MIC, includeMic)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, ScreenRecorderService::class.java).apply {
            action = ScreenRecorderService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun acknowledgeResult() {
        viewModelScope.launch { controller.reset() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenRecorderScreen(
    onBack: () -> Unit,
    viewModel: ScreenRecorderViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()

    var micPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micPermissionGranted = granted
        if (granted) viewModel.includeMic = true
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.start(context, result.resultCode, result.data!!)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Screen recorder") },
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
            Card {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Everything visible on your screen will be recorded, including notifications from other apps and " +
                            "potentially sensitive information. Android will ask for permission every time you start recording. " +
                            "This is required by Android and cannot be skipped.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Record microphone audio", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Microphone only. Recording audio from other apps is not supported in this version.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = viewModel.includeMic,
                    onCheckedChange = { checked ->
                        if (checked && !micPermissionGranted) {
                            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.includeMic = checked
                        }
                    },
                    enabled = state.phase !is RecordingPhase.Recording
                )
            }

            Spacer(Modifier.weight(1f))

            when (val phase = state.phase) {
                is RecordingPhase.Recording -> {
                    Text(
                        formatElapsed(state.elapsedMs),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Button(
                        onClick = { viewModel.stop(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Stop recording")
                    }
                }
                is RecordingPhase.Saving -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Saving…", modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                is RecordingPhase.Saved -> {
                    Text(
                        "Recording saved to Movies/CyroPlayer.",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Button(
                        onClick = { viewModel.acknowledgeResult() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("OK") }
                }
                is RecordingPhase.Error -> {
                    Text(
                        "Failed: ${phase.reason}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Button(
                        onClick = { viewModel.acknowledgeResult() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("OK") }
                }
                RecordingPhase.Idle -> {
                    Button(
                        onClick = {
                            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            projectionLauncher.launch(manager.createScreenCaptureIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.FiberManualRecord, contentDescription = null, tint = Color.Red)
                        Spacer(Modifier.width(8.dp))
                        Text("Start recording")
                    }
                }
            }
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
