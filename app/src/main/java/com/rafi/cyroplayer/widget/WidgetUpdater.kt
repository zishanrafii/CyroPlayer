package com.rafi.cyroplayer.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Called from PlaybackConnection on every playback state change. Deliberately a plain
 * object (not Hilt-injected) since PlaybackConnection already has an ApplicationContext
 * and this has no other dependencies — keeping it simple avoids a two-way DI dependency
 * between the playback and widget packages.
 */
object WidgetUpdater {
    private val scope = CoroutineScope(Dispatchers.Default)

    fun push(context: Context, title: String?, artist: String?, isPlaying: Boolean, hasMedia: Boolean) {
        scope.launch {
            val manager = GlanceAppWidgetManager(context)
            val ids = manager.getGlanceIds(CyroPlayerWidget::class.java)
            if (ids.isEmpty()) return@launch // no widget pinned — skip the work entirely
            ids.forEach { id ->
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[WidgetPrefsKeys.TITLE] = title ?: "CyroPlayer"
                        this[WidgetPrefsKeys.ARTIST] = artist ?: ""
                        this[WidgetPrefsKeys.IS_PLAYING] = isPlaying
                        this[WidgetPrefsKeys.HAS_MEDIA] = hasMedia
                    }
                }
            }
            CyroPlayerWidget().updateAll(context)
        }
    }
}
