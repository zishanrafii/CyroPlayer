package com.rafi.cyroplayer.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.rafi.cyroplayer.R

object WidgetPrefsKeys {
    val TITLE = stringPreferencesKey("widget_title")
    val ARTIST = stringPreferencesKey("widget_artist")
    val IS_PLAYING = booleanPreferencesKey("widget_is_playing")
    val HAS_MEDIA = booleanPreferencesKey("widget_has_media")
}

/**
 * Basic play/pause/next/prev home screen widget, built with Glance so its look stays
 * close to the in-app Compose UI without needing a separate RemoteViews XML layout.
 * State (current title/artist/isPlaying) is pushed in from [WidgetUpdater], which
 * PlaybackConnection calls on every playback change — the widget itself has no polling
 * loop, it just re-renders when told to.
 */
class CyroPlayerWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val title = prefs[WidgetPrefsKeys.TITLE] ?: "CyroPlayer"
            val artist = prefs[WidgetPrefsKeys.ARTIST] ?: "Nothing playing"
            val isPlaying = prefs[WidgetPrefsKeys.IS_PLAYING] ?: false
            WidgetContent(title = title, artist = artist, isPlaying = isPlaying)
        }
    }
}

@Composable
private fun WidgetContent(title: String, artist: String, isPlaying: Boolean) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(day = Color(0xFF16151A), night = Color(0xFF16151A))
            .cornerRadius(16.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = title,
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color.White, Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                text = artist,
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color(0xFF9C978B), Color(0xFF9C978B)), fontSize = 12.sp)
            )
        }
        Spacer(modifier = GlanceModifier.width(8.dp))
        Image(
            provider = ImageProvider(R.drawable.ic_widget_prev),
            contentDescription = "Previous",
            modifier = GlanceModifier.size(32.dp).clickable(actionRunCallback<PreviousAction>())
        )
        Spacer(modifier = GlanceModifier.width(4.dp))
        Image(
            provider = ImageProvider(if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play),
            contentDescription = if (isPlaying) "Pause" else "Play",
            modifier = GlanceModifier.size(40.dp).clickable(
                actionRunCallback<PlayPauseAction>(actionParametersOf())
            )
        )
        Spacer(modifier = GlanceModifier.width(4.dp))
        Image(
            provider = ImageProvider(R.drawable.ic_widget_next),
            contentDescription = "Next",
            modifier = GlanceModifier.size(32.dp).clickable(actionRunCallback<NextAction>())
        )
    }
}
