package com.rafi.cyroplayer.ui.theme

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Copies a font file the user picked via the system file picker (SAF) into app-internal
 * storage. We can't just keep the content:// Uri long-term — permission grants for
 * ACTION_OPEN_DOCUMENT are not guaranteed persistable across reboots unless
 * takePersistableUriPermission succeeds, which some providers refuse — so copying the
 * bytes once, up front, is the reliable option and matches how most apps handle "import
 * a file to use forever" flows.
 */
object FontImportManager {

    private fun fontsDir(context: Context): File =
        File(context.filesDir, "fonts").apply { mkdirs() }

    suspend fun importFont(context: Context, uri: Uri, displayName: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val extension = when {
                    displayName.endsWith(".otf", ignoreCase = true) -> "otf"
                    else -> "ttf"
                }
                val destination = File(fontsDir(context), "custom_font.$extension")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                } ?: return@runCatching null
                destination.absolutePath
            }.getOrNull()
        }
}
