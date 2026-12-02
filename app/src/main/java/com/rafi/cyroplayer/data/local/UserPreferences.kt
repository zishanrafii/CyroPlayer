package com.rafi.cyroplayer.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

val Context.userPrefsDataStore by preferencesDataStore(name = "cyro_user_prefs")

/** The six hand-designed themes plus Material You, which is intentionally its own mode
 *  rather than a seventh named palette — it derives its colors from the system wallpaper,
 *  so it doesn't make sense to also apply a fixed accent/light-dark pairing on top of it. */
enum class AppTheme {
    MATERIAL_YOU, AMOLED, DARK, LIGHT, GOLD_LUXURY, GLASS, NEON
}

enum class FontChoice {
    DEFAULT, SERIF, MONOSPACE, CURSIVE, CUSTOM
}

/** Alternate launcher icons, wired to <activity-alias> entries in the manifest. */
enum class IconPack {
    DEFAULT, AMOLED, GOLD, NEON
}

data class CustomizationSettings(
    val theme: AppTheme = AppTheme.DARK,
    /** ARGB, null = use the theme's built-in accent. Ignored when theme == MATERIAL_YOU. */
    val customAccentArgb: Long? = null,
    val fontChoice: FontChoice = FontChoice.DEFAULT,
    /** Absolute path to an imported .ttf/.otf, set only when fontChoice == CUSTOM. */
    val customFontPath: String? = null,
    val iconPack: IconPack = IconPack.DEFAULT,
    /** Media notification: whether the favorite toggle appears as a notification action. */
    val notificationShowFavorite: Boolean = true,
    /** Screenshot format preference. */
    val screenshotAsJpeg: Boolean = false,
    /** Xplayer-style "Background Play": when true, playback (audio continues even for video)
     *  keeps going after the app task is swiped away; when false, playback pauses. */
    val backgroundPlayEnabled: Boolean = true
)

/**
 * Central Flow-backed settings store for everything added in Phase 5 (theme, accent,
 * font, icon pack, notification layout). Deliberately separate from the Phase 4
 * Room-backed privacy tables — this is lightweight key/value UI preference state,
 * not relational data, so DataStore Preferences is the right tool rather than adding
 * more Room entities for single-row settings.
 */
@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        val FONT_CHOICE = stringPreferencesKey("font_choice")
        val CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        val ICON_PACK = stringPreferencesKey("icon_pack")
        val NOTIF_SHOW_FAVORITE = booleanPreferencesKey("notif_show_favorite")
        val SCREENSHOT_JPEG = booleanPreferencesKey("screenshot_as_jpeg")
        val LAST_GIF_DURATION_SEC = intPreferencesKey("last_gif_duration_sec")
        val BACKGROUND_PLAY = booleanPreferencesKey("background_play_enabled")
    }

    val settings: Flow<CustomizationSettings> = context.userPrefsDataStore.data.map { prefs ->
        CustomizationSettings(
            theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.DARK,
            customAccentArgb = prefs[Keys.ACCENT_ARGB],
            fontChoice = prefs[Keys.FONT_CHOICE]?.let { runCatching { FontChoice.valueOf(it) }.getOrNull() }
                ?: FontChoice.DEFAULT,
            customFontPath = prefs[Keys.CUSTOM_FONT_PATH],
            iconPack = prefs[Keys.ICON_PACK]?.let { runCatching { IconPack.valueOf(it) }.getOrNull() }
                ?: IconPack.DEFAULT,
            notificationShowFavorite = prefs[Keys.NOTIF_SHOW_FAVORITE] ?: true,
            screenshotAsJpeg = prefs[Keys.SCREENSHOT_JPEG] ?: false,
            backgroundPlayEnabled = prefs[Keys.BACKGROUND_PLAY] ?: true
        )
    }

    val lastGifDurationSeconds: Flow<Int> = context.userPrefsDataStore.data.map {
        it[Keys.LAST_GIF_DURATION_SEC] ?: 3
    }

    suspend fun setTheme(theme: AppTheme) {
        context.userPrefsDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setCustomAccent(argb: Long?) {
        context.userPrefsDataStore.edit {
            if (argb == null) it.remove(Keys.ACCENT_ARGB) else it[Keys.ACCENT_ARGB] = argb
        }
    }

    suspend fun setFontChoice(choice: FontChoice, customPath: String? = null) {
        context.userPrefsDataStore.edit {
            it[Keys.FONT_CHOICE] = choice.name
            if (customPath != null) it[Keys.CUSTOM_FONT_PATH] = customPath
        }
    }

    suspend fun setIconPack(pack: IconPack) {
        context.userPrefsDataStore.edit { it[Keys.ICON_PACK] = pack.name }
    }

    suspend fun setNotificationShowFavorite(show: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.NOTIF_SHOW_FAVORITE] = show }
    }

    suspend fun setScreenshotAsJpeg(jpeg: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.SCREENSHOT_JPEG] = jpeg }
    }

    suspend fun setBackgroundPlayEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.BACKGROUND_PLAY] = enabled }
    }

    suspend fun setLastGifDuration(seconds: Int) {
        context.userPrefsDataStore.edit { it[Keys.LAST_GIF_DURATION_SEC] = seconds }
    }
}
