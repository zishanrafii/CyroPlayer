package com.rafi.cyroplayer.playback

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class ConversionTarget {
    /** Clip only — keep the original codecs/container, just cut the selected range. */
    TRIM_ONLY,
    /** Re-encode to a widely-compatible MP4 (H.264 video / AAC audio). */
    MP4_H264_AAC,
    /** Drop the video track entirely, keep audio only (AAC in an M4A container). */
    AUDIO_ONLY_AAC
}

sealed class TransformProgress {
    data class Running(val percent: Int) : TransformProgress()
    data class Success(val uri: Uri) : TransformProgress()
    data class Failure(val reason: String) : TransformProgress()
}

/**
 * Trims a clip out of a media source and optionally re-encodes it, using Media3
 * Transformer — Google's actively maintained on-device transcode API. This is
 * deliberately NOT built on ffmpeg-kit: that project is archived/discontinued, and
 * building a new (2026) feature on a dead dependency would be a maintenance trap.
 * Transformer trades some format flexibility (no arbitrary container/codec matrix like
 * ffmpeg has) for being hardware-accelerated, actively supported by Google, and not an
 * abandoned third-party binary blob.
 */
@Singleton
class MediaTransformerController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val progressHandler = Handler(Looper.getMainLooper())
    private var pollingRunnable: Runnable? = null

    @OptIn(UnstableApi::class)
    fun trimAndConvert(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        target: ConversionTarget,
        onUpdate: (TransformProgress) -> Unit
    ): Transformer {
        val isAudioOnly = target == ConversionTarget.AUDIO_ONLY_AAC
        val extension = if (isAudioOnly) "m4a" else "mp4"
        val outputFile = File(context.cacheDir, "cyro_transform_${System.currentTimeMillis()}.$extension")

        val mediaItem = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveVideo(isAudioOnly)
            .build()

        val transformerBuilder = Transformer.Builder(context)
        if (target != ConversionTarget.TRIM_ONLY) {
            transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
            if (!isAudioOnly) transformerBuilder.setVideoMimeType(MimeTypes.VIDEO_H264)
        }

        val transformer = transformerBuilder
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopPolling()
                    MainScope().launch {
                        val publishedUri = MediaStoreExport.publishMediaFile(context, outputFile, isAudioOnly)
                        onUpdate(
                            if (publishedUri != null) TransformProgress.Success(publishedUri)
                            else TransformProgress.Failure("Could not save to your gallery.")
                        )
                    }
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    stopPolling()
                    outputFile.delete()
                    onUpdate(TransformProgress.Failure(exportException.message ?: "Conversion failed."))
                }
            })
            .build()

        transformer.start(editedItem, outputFile.absolutePath)
        startPolling(transformer, onUpdate)
        return transformer
    }

    private fun startPolling(transformer: Transformer, onUpdate: (TransformProgress) -> Unit) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(holder)
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    onUpdate(TransformProgress.Running(holder.progress.coerceIn(0, 100)))
                }
                progressHandler.postDelayed(this, 250)
            }
        }
        pollingRunnable = runnable
        progressHandler.post(runnable)
    }

    private fun stopPolling() {
        pollingRunnable?.let { progressHandler.removeCallbacks(it) }
        pollingRunnable = null
    }

    fun cancel(transformer: Transformer) {
        stopPolling()
        transformer.cancel()
    }
}
