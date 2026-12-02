package com.rafi.cyroplayer.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.rafi.cyroplayer.R
import com.rafi.cyroplayer.playback.MediaStoreExport
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Runs the actual screen capture. Split out from the UI/ViewModel layer because this
 * *must* be a foreground service — once the user backgrounds the app (e.g. to record
 * another app), a plain in-process recorder would get killed. The MediaProjection
 * consent token (resultCode + Intent) is obtained once by the Activity and handed to
 * this service via ACTION_START; it cannot be reused across separate recordings — a new
 * consent prompt is required every time the user starts a new recording, which is an
 * Android platform restriction, not a choice made here.
 *
 * Audio is optionally the *microphone*, not internal/app playback audio. Capturing other
 * apps' audio (AudioPlaybackCaptureConfiguration) needs a hand-built AudioRecord +
 * MediaCodec + MediaMuxer pipeline instead of MediaRecorder's simpler Surface+mic path —
 * left out of this pass to keep the feature shippable; see README.
 */
@AndroidEntryPoint
class ScreenRecorderService : Service() {

    @Inject lateinit var controller: ScreenRecorderController

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: android.hardware.display.VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var timerJob: Job? = null
    private var startElapsedRealtime = 0L
    // MediaProjection can invoke onStop while our ACTION_STOP also calls finishRecording.
    // Guard finalization so recorder stop/release and export happen exactly once.
    private var isFinishingRecording = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, android.app.Activity.RESULT_CANCELED)
                val data = getParcelableExtraCompat(intent, EXTRA_RESULT_DATA)
                val includeMic = intent.getBooleanExtra(EXTRA_INCLUDE_MIC, false)
                if (resultCode != android.app.Activity.RESULT_OK || data == null) {
                    controller.updatePhase(RecordingPhase.Error("Screen recording permission was not granted."))
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundNotification()
                beginRecording(resultCode, data, includeMic)
            }
            ACTION_STOP -> finishRecording()
        }
        return START_NOT_STICKY
    }

    private fun beginRecording(resultCode: Int, data: Intent, includeMic: Boolean) {
        isFinishingRecording = false
        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = projectionManager.getMediaProjection(resultCode, data)
        if (projection == null) {
            controller.updatePhase(RecordingPhase.Error("Could not start screen capture."))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        mediaProjection = projection
        // Required since Android 14: a callback must be registered before creating the
        // VirtualDisplay, and the system may call onStop() itself (e.g. user revokes via
        // the system's own "stop recording" chip) — treat that the same as our own stop.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { finishRecording() }
        }, Handler(Looper.getMainLooper()))

        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val densityDpi = metrics.densityDpi

        val file = File(cacheDir, "cyro_screenrec_${System.currentTimeMillis()}.mp4")
        outputFile = file

        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            recorder.apply {
                if (includeMic) setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                if (includeMic) setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoSize(width, height)
                setVideoEncodingBitRate(8_000_000)
                setVideoFrameRate(30)
                setOutputFile(file.absolutePath)
                prepare()
            }
        } catch (e: Exception) {
            isFinishingRecording = true
            runCatching { recorder.release() }
            file.delete()
            controller.updatePhase(RecordingPhase.Error("Could not prepare the recorder: ${e.message}"))
            runCatching { projection.stop() }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        mediaRecorder = recorder

        try {
            virtualDisplay = projection.createVirtualDisplay(
                "CyroPlayerScreenRecord",
                width, height, densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface, null, null
            ) ?: error("Could not create the screen display")
            recorder.start()
        } catch (e: Exception) {
            isFinishingRecording = true
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
            mediaRecorder = null
            runCatching { virtualDisplay?.release() }
            virtualDisplay = null
            runCatching { projection.stop() }
            mediaProjection = null
            file.delete()
            controller.updatePhase(RecordingPhase.Error("Could not start recording: ${e.message}"))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        startElapsedRealtime = SystemClock.elapsedRealtime()
        controller.updatePhase(RecordingPhase.Recording)
        timerJob = serviceScope.launch {
            while (isActive) {
                controller.updateElapsed(SystemClock.elapsedRealtime() - startElapsedRealtime)
                delay(500)
            }
        }
    }

    private fun finishRecording() {
        if (isFinishingRecording) return
        isFinishingRecording = true
        timerJob?.cancel()
        controller.updatePhase(RecordingPhase.Saving)

        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        mediaProjection?.stop()
        mediaProjection = null

        val file = outputFile
        serviceScope.launch {
            val uri = file?.takeIf { it.exists() && it.length() > 0 }
                ?.let { MediaStoreExport.publishMediaFile(this@ScreenRecorderService, it, isAudio = false) }
            controller.updatePhase(
                if (uri != null) RecordingPhase.Saved(uri) else RecordingPhase.Error("Could not save the recording.")
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startForegroundNotification() {
        val channelId = "screen_recorder"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Screen recording", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 0,
            Intent(this, ScreenRecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("CyroPlayer is recording your screen")
            .setContentText("Tap to stop recording")
            .setSmallIcon(R.drawable.ic_notif_record)
            .addAction(0, "Stop", stopPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        timerJob?.cancel()
        runCatching { mediaRecorder?.release() }
        runCatching { virtualDisplay?.release() }
        runCatching { mediaProjection?.stop() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.rafi.cyroplayer.recorder.START"
        const val ACTION_STOP = "com.rafi.cyroplayer.recorder.STOP"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_RESULT_DATA = "resultData"
        const val EXTRA_INCLUDE_MIC = "includeMic"
        private const val NOTIFICATION_ID = 4201

        private fun getParcelableExtraCompat(intent: Intent, key: String): Intent? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(key, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(key)
            }
    }
}
