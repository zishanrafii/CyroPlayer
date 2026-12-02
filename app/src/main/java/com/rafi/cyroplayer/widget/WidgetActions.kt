package com.rafi.cyroplayer.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.rafi.cyroplayer.playback.PlaybackConnection
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Glance instantiates ActionCallback classes by reflection (no-arg constructor), so they
 * can't be constructor-injected by Hilt the normal way. This EntryPoint is the standard
 * pattern for reaching a Hilt singleton (PlaybackConnection) from such a class.
 *
 * Known limitation: if the app process was killed, the very first widget tap only
 * triggers PlaybackConnection's (async) MediaController reconnect — that first tap can
 * be a no-op while the connection finishes. Subsequent taps work immediately. This is a
 * standard limitation of any widget driving a MediaSession in a dead process, not
 * something specific to this implementation.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
private interface PlaybackConnectionEntryPoint {
    fun playbackConnection(): PlaybackConnection
}

private fun playbackConnectionOf(context: Context): PlaybackConnection =
    EntryPointAccessors.fromApplication(context.applicationContext, PlaybackConnectionEntryPoint::class.java)
        .playbackConnection()

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        playbackConnectionOf(context).togglePlayPause()
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        playbackConnectionOf(context).skipNext()
    }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        playbackConnectionOf(context).skipPrevious()
    }
}
