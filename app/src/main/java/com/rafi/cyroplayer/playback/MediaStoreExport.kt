package com.rafi.cyroplayer.playback

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Safely publishes generated media to the user's public media library. */
object MediaStoreExport {

    suspend fun saveBitmap(context: Context, bitmap: Bitmap, fileName: String, asJpeg: Boolean): Uri? =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) return@withContext null
            val mimeType = if (asJpeg) "image/jpeg" else "image/png"
            val format = if (asJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CyroPlayer")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                writePendingItem(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) { uri ->
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        check(bitmap.compress(format, 92, out)) { "Bitmap encoding failed" }
                    } ?: error("Could not open the output file")
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "CyroPlayer")
                check(dir.exists() || dir.mkdirs()) { "Could not create the export folder" }
                val file = File(dir, fileName)
                try {
                    FileOutputStream(file).use { out -> check(bitmap.compress(format, 92, out)) }
                    @Suppress("DEPRECATION")
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mimeType), null)
                    Uri.fromFile(file)
                } catch (error: Exception) {
                    file.delete()
                    throw error
                }
            }
        }

    suspend fun saveGif(context: Context, bytes: ByteArray, fileName: String): Uri? =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) return@withContext null
            require(bytes.isNotEmpty()) { "GIF data is empty" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/gif")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CyroPlayer")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                writePendingItem(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) { uri ->
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Could not open the output file")
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "CyroPlayer")
                check(dir.exists() || dir.mkdirs()) { "Could not create the export folder" }
                val file = File(dir, fileName)
                try {
                    FileOutputStream(file).use { it.write(bytes) }
                    @Suppress("DEPRECATION")
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/gif"), null)
                    Uri.fromFile(file)
                } catch (error: Exception) {
                    file.delete()
                    throw error
                }
            }
        }

    /** Deletes the cache source only after the destination has been fully published. */
    suspend fun publishMediaFile(context: Context, sourceFile: File, isAudio: Boolean): Uri? =
        withContext(Dispatchers.IO) {
            if (!sourceFile.isFile || sourceFile.length() <= 0L) return@withContext null
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) return@withContext null
            val mimeType = if (isAudio) "audio/mp4" else "video/mp4"
            val collection = if (isAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val relativeDir = (if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES) + "/CyroPlayer"
            val published = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                writePendingItem(context, collection, values) { uri ->
                    context.contentResolver.openOutputStream(uri)?.use { out -> sourceFile.inputStream().use { it.copyTo(out) } }
                        ?: error("Could not open the output file")
                }
            } else {
                val publicDirectory = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
                val dir = File(Environment.getExternalStoragePublicDirectory(publicDirectory), "CyroPlayer")
                check(dir.exists() || dir.mkdirs()) { "Could not create the export folder" }
                val destination = File(dir, sourceFile.name)
                sourceFile.copyTo(destination, overwrite = true)
                @Suppress("DEPRECATION")
                android.media.MediaScannerConnection.scanFile(context, arrayOf(destination.absolutePath), arrayOf(mimeType), null)
                Uri.fromFile(destination)
            }
            if (published != null) sourceFile.delete()
            published
        }

    private inline fun writePendingItem(
        context: Context,
        collection: Uri,
        values: ContentValues,
        write: (Uri) -> Unit
    ): Uri? {
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return null
        try {
            write(uri)
            val publishValues = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            check(resolver.update(uri, publishValues, null, null) > 0) { "Could not publish the exported file" }
            return uri
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }
}
