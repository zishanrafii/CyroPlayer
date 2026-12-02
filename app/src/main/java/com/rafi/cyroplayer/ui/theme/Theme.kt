package com.rafi.cyroplayer.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rafi.cyroplayer.data.local.AppTheme
import com.rafi.cyroplayer.data.local.CustomizationSettings
import kotlin.math.max
import kotlin.math.min

private val DarkColors = darkColorScheme(
    primary = Amber, onPrimary = Charcoal, secondary = Teal,
    background = Charcoal, surface = CharcoalElevated,
    onBackground = Cream, onSurface = Cream, error = Rust, outline = AmberDim
)

private val LightColors = lightColorScheme(
    primary = AmberDim, onPrimary = Cream, secondary = Teal,
    background = Cream, surface = Color.White,
    onBackground = Charcoal, onSurface = Charcoal, error = Rust
)

private val AmoledColors = darkColorScheme(
    primary = Amber, onPrimary = AmoledBlack, secondary = Teal,
    background = AmoledBlack, surface = AmoledSurface,
    onBackground = Cream, onSurface = Cream, error = Rust, outline = AmoledOutline
)

private val GoldLuxuryColors = darkColorScheme(
    primary = Gold, onPrimary = LuxuryBlack, secondary = GoldDim,
    background = LuxuryBlack, surface = LuxurySurface,
    onBackground = LuxuryCream, onSurface = LuxuryCream, error = Rust, outline = GoldDim
)

private val GlassColors = darkColorScheme(
    primary = GlassAccent, onPrimary = GlassBackdropStart, secondary = GlassAccent,
    background = GlassBackdropStart, surface = GlassSurface,
    onBackground = GlassText, onSurface = GlassText, error = Rust, outline = GlassOutline
)

private val NeonColors = darkColorScheme(
    primary = NeonMagenta, onPrimary = NeonBlack, secondary = NeonCyan,
    background = NeonBlack, surface = NeonSurface,
    onBackground = NeonText, onSurface = NeonText, error = Rust, outline = NeonMagenta
)

/** True for every theme except Light — used to pick which system bar icon style to request. */
fun AppTheme.isDarkByDefault(): Boolean = this != AppTheme.LIGHT

/**
 * Overrides primary/secondary with a user-chosen accent color, deriving a readable
 * onPrimary (black or white) from the accent's relative luminance rather than assuming
 * white always works — a light custom accent (e.g. pale yellow) needs dark text on it.
 */
private fun ColorScheme.withCustomAccent(accentArgb: Long?): ColorScheme {
    if (accentArgb == null) return this
    val accent = Color(accentArgb)
    val luminance = 0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue
    val onAccent = if (luminance > 0.55f) Color.Black else Color.White
    return copy(primary = accent, onPrimary = onAccent, secondary = accent)
}

@Composable
private fun resolveColorScheme(settings: CustomizationSettings, darkTheme: Boolean): ColorScheme {
    val context = LocalContext.current
    val base = when (settings.theme) {
        AppTheme.MATERIAL_YOU -> {
            // Wallpaper-derived dynamic color, Android 12+ only. Below API 31 there's no
            // system palette to draw from, so we fall back to the hand-built Dark/Light pair.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) DarkColors else LightColors
            }
        }
        AppTheme.AMOLED -> AmoledColors
        AppTheme.DARK -> DarkColors
        AppTheme.LIGHT -> LightColors
        AppTheme.GOLD_LUXURY -> GoldLuxuryColors
        AppTheme.GLASS -> GlassColors
        AppTheme.NEON -> NeonColors
    }
    // Material You already reflects the user's own wallpaper — layering a manual accent
    // on top would defeat the point, so the accent override only applies to named themes.
    return if (settings.theme == AppTheme.MATERIAL_YOU) base else base.withCustomAccent(settings.customAccentArgb)
}

@Composable
fun MediaPlayerTheme(
    settings: CustomizationSettings = CustomizationSettings(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = resolveColorScheme(settings, darkTheme)
    val typography = resolveTypography(settings)
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

/**
 * Frosted-glass surface treatment for the Glass theme: a real backdrop blur on API 31+
 * (RenderEffect-backed), falling back to a plain translucent fill on older devices where
 * Compose has no blur API. Intentionally opt-in per-composable rather than baked into
 * every Surface/Card in the app — retrofitting glassmorphism across all existing screens
 * is a much larger redesign than Phase 5's scope; this gives new/updated screens the tool.
 */
fun Modifier.glassPanel(radius: Float = 18f): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(radius = min(max(radius, 0f), 24f).dp)
    } else {
        this
    }
