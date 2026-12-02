package com.rafi.cyroplayer.playback

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

sealed class ScreenshotResult {
    data class Success(val uri: Uri) : ScreenshotResult()
    data class Failure(val reason: String) : ScreenshotResult()
}

/**
 * Captures exactly what's on screen for the current video frame using PixelCopy against
 * the PlayerView's live SurfaceView, rather than re-decoding the source file with
 * MediaMetadataRetriever. PixelCopy reflects whatever is actually being rendered
 * (correct for network streams too, since it doesn't care what protocol produced the
 * frame — it just reads the compositor's surface), which a re-decode approach wouldn't
 * guarantee for non-seekable/live sources.
 */
@Singleton
class ScreenshotController @Inject constructor() {

    suspend fun capture(context: Context, surfaceView: SurfaceView, asJpeg: Boolean): ScreenshotResult {
        val bitmap = captureBitmap(surfaceView)
            ?: return ScreenshotResult.Failure("Could not capture a frame.")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val ext = if (asJpeg) "jpg" else "png"
        val uri = MediaStoreExport.saveBitmap(context, bitmap, "CyroPlayer_$stamp.$ext", asJpeg)
        bitmap.recycle()
        return uri?.let { ScreenshotResult.Success(it) } ?: ScreenshotResult.Failure("Could not save to your gallery.")
    }

    private suspend fun captureBitmap(surfaceView: SurfaceView): Bitmap? {
        val width = surfaceView.width
        val height = surfaceView.height
        if (width <= 0 || height <= 0) return null
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return suspendCancellableCoroutine { continuation ->
            try {
                PixelCopy.request(surfaceView, bitmap, { result ->
                    if (result == PixelCopy.SUCCESS) {
                        continuation.resume(bitmap)
                    } else {
                        continuation.resume(null)
                    }
                }, Handler(Looper.getMainLooper()))
            } catch (e: IllegalArgumentException) {
                // Thrown if the surface isn't attached/valid at capture time (e.g. the
                // player just switched sources) — treat as a capture miss, not a crash.
                continuation.resume(null)
            }
        }
    }
}
