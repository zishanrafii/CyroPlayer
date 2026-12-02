package com.rafi.cyroplayer.playback

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

sealed class GifExportResult {
    data class Success(val uri: Uri, val frameCount: Int) : GifExportResult()
    data class Failure(val reason: String) : GifExportResult()
}

/**
 * Builds a short animated GIF from a clip of the current media source, using
 * MediaMetadataRetriever to pull individual frames and [GifEncoder] to assemble them.
 *
 * Unlike [ScreenshotController] (which grabs the exact live-rendered frame via
 * PixelCopy), this re-decodes the source directly because it needs many frames across a
 * time span, not just "whatever is on screen right now". That means it inherits
 * MediaMetadataRetriever's source support: local files and seekable HTTP/HLS/DASH VOD
 * work reliably; RTSP and live (non-seekable) streams are not guaranteed to work, since
 * the retriever needs random seek access to pull frames ahead of/behind the current
 * position.
 */
@Singleton
class ClipGifExporter @Inject constructor() {

    suspend fun export(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        durationMs: Long,
        fps: Int = 8,
        targetWidth: Int = 320
    ): GifExportResult = withContext(Dispatchers.Default) {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            withContext(Dispatchers.IO) {
                if (sourceUri.scheme == "http" || sourceUri.scheme == "https") {
                    retriever.setDataSource(sourceUri.toString(), emptyMap())
                } else {
                    retriever.setDataSource(context, sourceUri)
                }
            }

            val sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: targetWidth
            val sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: targetWidth
            val targetHeight = (targetWidth * sourceHeight / sourceWidth.coerceAtLeast(1)).coerceAtLeast(1)

            val frameCount = ((durationMs / 1000.0) * fps).toInt().coerceIn(2, 60)
            val intervalMs = durationMs / frameCount

            for (i in 0 until frameCount) {
                val timeUs = (startMs + i * intervalMs) * 1000
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val scaled = if (frame.width != targetWidth || frame.height != targetHeight) {
                        Bitmap.createScaledBitmap(frame, targetWidth, targetHeight, true).also {
                            if (it !== frame) frame.recycle()
                        }
                    } else frame
                    frames.add(scaled)
                }
            }

            if (frames.isEmpty()) {
                return@withContext GifExportResult.Failure("Could not capture frames from this source. GIF export is not available for live or RTSP streams.")
            }

            val encoder = GifEncoder(targetWidth, targetHeight)
            val outputStream = ByteArrayOutputStream()
            encoder.encode(frames, delayCentiseconds = (100 / fps).coerceAtLeast(2), out = outputStream)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val uri = MediaStoreExport.saveGif(context, outputStream.toByteArray(), "CyroPlayer_$stamp.gif")
            uri?.let { GifExportResult.Success(it, frames.size) }
                ?: GifExportResult.Failure("Could not save to your gallery.")
        } catch (e: Exception) {
            GifExportResult.Failure(e.message ?: "GIF export failed.")
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
            retriever.release()
        }
    }
}
