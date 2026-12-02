package com.rafi.cyroplayer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rafi.cyroplayer.data.local.CustomizationSettings
import com.rafi.cyroplayer.data.local.FontChoice
import java.io.File

/** Display/body face — this is what [FontChoice] switches. */
fun resolveFontFamily(choice: FontChoice, customFontPath: String?): FontFamily = when (choice) {
    FontChoice.DEFAULT -> FontFamily.SansSerif
    FontChoice.SERIF -> FontFamily.Serif
    FontChoice.MONOSPACE -> FontFamily.Monospace
    FontChoice.CURSIVE -> FontFamily.Cursive
    FontChoice.CUSTOM -> {
        val file = customFontPath?.let { File(it) }
        if (file != null && file.exists()) {
            runCatching { FontFamily(Font(file)) }.getOrDefault(FontFamily.SansSerif)
        } else {
            FontFamily.SansSerif
        }
    }
}

/**
 * Builds Typography from the current customization settings. [labelSmall] (durations,
 * timestamps, counters) deliberately stays monospace regardless of the chosen font —
 * proportional digits jitter distractingly in a live position counter.
 */
@Composable
fun resolveTypography(settings: CustomizationSettings): Typography {
    val family = remember(settings.fontChoice, settings.customFontPath) {
        resolveFontFamily(settings.fontChoice, settings.customFontPath)
    }
    return remember(family) {
        Typography(
            headlineLarge = TextStyle(
                fontFamily = family, fontWeight = FontWeight.Bold,
                fontSize = 28.sp, letterSpacing = (-0.5).sp
            ),
            titleMedium = TextStyle(
                fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 18.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 15.sp
            ),
            labelSmall = TextStyle(
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Normal,
                fontSize = 12.sp, letterSpacing = 0.5.sp
            )
        )
    }
}

/** Kept for any call site still referencing the old static value directly. */
val AppTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-0.5).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Normal, fontSize = 12.sp, letterSpacing = 0.5.sp)
)
