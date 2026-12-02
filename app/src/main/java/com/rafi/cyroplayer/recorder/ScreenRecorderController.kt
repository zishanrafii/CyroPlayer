package com.rafi.cyroplayer.recorder

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

sealed class RecordingPhase {
    data object Idle : RecordingPhase()
    data object Recording : RecordingPhase()
    data object Saving : RecordingPhase()
    data class Saved(val uri: Uri) : RecordingPhase()
    data class Error(val reason: String) : RecordingPhase()
}

data class ScreenRecorderUiState(
    val phase: RecordingPhase = RecordingPhase.Idle,
    val elapsedMs: Long = 0L
)

/**
 * Shared between [ScreenRecorderService] (which writes state as recording progresses)
 * and the UI (which just observes). Deliberately a plain in-process StateFlow rather than
 * a bound-service/Messenger setup — the service always runs in this app's default process
 * (no `android:process` override), so there's no real IPC boundary to cross, and adding
 * one here would just be ceremony.
 */
@Singleton
class ScreenRecorderController @Inject constructor() {
    private val _state = MutableStateFlow(ScreenRecorderUiState())
    val state: StateFlow<ScreenRecorderUiState> = _state.asStateFlow()

    fun updatePhase(phase: RecordingPhase) {
        _state.update {
            it.copy(phase = phase, elapsedMs = if (phase is RecordingPhase.Recording) 0L else it.elapsedMs)
        }
    }

    fun updateElapsed(elapsedMs: Long) {
        _state.update { it.copy(elapsedMs = elapsedMs) }
    }

    fun reset() {
        _state.update { ScreenRecorderUiState() }
    }
}
