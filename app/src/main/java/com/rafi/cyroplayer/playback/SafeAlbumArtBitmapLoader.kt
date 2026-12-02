package com.rafi.cyroplayer.playback

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/** Cap notification/lock-screen artwork at this size — plenty for any launcher density. */
private const val MAX_ARTWORK_DIMENSION_PX = 512

/**
 * media3's default [BitmapLoader] (used automatically when [MediaSession.Builder] isn't given
 * one) decodes artwork at full resolution with no size cap. That's fine for a normal 300x300
 * embedded cover, but crashes the process when a track's legacy MediaStore album art
 * (content://media/external/audio/albumart/{id}) is unusually large — this is the root cause
 * behind the "NotificationProvider ... Failed to load bitmap: OutOfMemoryError" crash seen in
 * production logs (a ~256MB single-allocation attempt).
 *
 * This loader always reads the image bounds first, computes a [BitmapFactory.Options.inSampleSize]
 * that keeps the decoded bitmap under [MAX_ARTWORK_DIMENSION_PX] on its longest side, and only
 * then decodes the real pixels. It also never lets a decode explode into a process crash: an
 * [OutOfMemoryError] here is turned into a failed future, which media3 just treats as "no
 * artwork" instead of killing the app.
 */
@UnstableApi
class SafeAlbumArtBitmapLoader(
    private val contentResolver: ContentResolver
) : BitmapLoader {

    // Decoding is blocking I/O + CPU work; media3 expects this off the calling thread anyway,
    // and a single-thread executor is enough since we only ever load one now-playing artwork
    // at a time.
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        executor.submit<Bitmap> {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)

                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
                }
                BitmapFactory.decodeByteArray(data, 0, data.size, opts)
                    ?: error("Could not decode artwork from byte array")
            } catch (oom: OutOfMemoryError) {
                error("Artwork too large to decode even downsampled")
            }
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        executor.submit<Bitmap> {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }

                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
                }
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                } ?: error("Could not decode artwork at $uri")
            } catch (oom: OutOfMemoryError) {
                error("Artwork at $uri too large to decode even downsampled")
            }
        }

    private fun calculateInSampleSize(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= MAX_ARTWORK_DIMENSION_PX || h / 2 >= MAX_ARTWORK_DIMENSION_PX) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }
}
