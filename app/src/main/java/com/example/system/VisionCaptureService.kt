package com.example.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.R
import java.util.concurrent.atomic.AtomicBoolean
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class VisionCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var recognizer: TextRecognizer? = null
    private val isReleasing = AtomicBoolean(false)
    private val isOcrInFlight = AtomicBoolean(false)
    private var lastOcrAt = 0L
    @Volatile private var capturePaused = true
    private var projectionCallback: MediaProjection.Callback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releaseCapture(markStopped = true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                capturePaused = true
                VisionSessionState.paused()
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                lastOcrAt = 0L
                capturePaused = false
                VisionSessionState.resumed()
                return START_NOT_STICKY
            }
        }
        if (projection != null) return START_NOT_STICKY

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultCode == 0 || resultData == null) {
            VisionSessionState.failed("Screen capture permission was not received.")
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            startForegroundCompat()
            startCapture(resultCode, resultData)
        } catch (error: Exception) {
            releaseCapture()
            VisionSessionState.failed("Could not start Vision: ${error.message ?: "foreground service error"}.")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Rembrandt Vision", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = Intent(this, VisionCaptureService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            8201,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Rembrandt Vision is active")
            .setContentText("On-device screen text recognition is running. Tap Stop to end capture.")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .addAction(0, "Stop", stopPending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startCapture(resultCode: Int, resultData: Intent) {
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            val density = metrics.densityDpi

            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            lastOcrAt = 0L
            workerThread = HandlerThread("RembrandtVisionOCR").apply { start() }
            val handler = Handler(workerThread!!.looper)
            workerHandler = handler
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader?.setOnImageAvailableListener(::onImageAvailable, handler)

            projectionCallback = object : MediaProjection.Callback() {
                override fun onStop() {
                    releaseCapture(markStopped = true)
                    stopSelf()
                }
            }
            projection?.registerCallback(projectionCallback!!, handler)

            virtualDisplay = projection?.createVirtualDisplay(
                "RembrandtVision",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                handler
            )
            if (virtualDisplay == null) {
                VisionSessionState.failed("Could not start the screen capture display.")
                releaseCapture()
                stopSelf()
                return
            }
            capturePaused = true
            VisionSessionState.started(paused = true)
        } catch (error: SecurityException) {
            VisionSessionState.failed("Android denied screen capture: ${error.message ?: "permission error"}.")
            releaseCapture()
            stopSelf()
        } catch (error: Exception) {
            VisionSessionState.failed("Could not start Vision: ${error.message ?: "unknown error"}.")
            releaseCapture()
            stopSelf()
        }
    }

    private fun onImageAvailable(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        if (capturePaused || isReleasing.get()) {
            image.close()
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastOcrAt < OCR_INTERVAL_MS) {
            image.close()
            return
        }
        lastOcrAt = now

        if (!isOcrInFlight.compareAndSet(false, true)) { image.close(); return }
        val bitmap = image.toBitmap()
        image.close()
        if (bitmap == null) { isOcrInFlight.set(false); return }
        val activeRecognizer = recognizer
        if (activeRecognizer == null || isReleasing.get()) { bitmap.recycle(); isOcrInFlight.set(false); return }
        try {
            activeRecognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result -> if (!isReleasing.get() && !capturePaused) VisionSessionState.updateText(result.text) }
                .addOnFailureListener { error ->
                    if (!isReleasing.get() && !capturePaused) VisionSessionState.warning("On-device text recognition issue: ${error.message ?: "unknown error"}.")
                }
                .addOnCompleteListener { bitmap.recycle(); isOcrInFlight.set(false) }
        } catch (error: Exception) {
            bitmap.recycle()
            isOcrInFlight.set(false)
            if (!isReleasing.get()) VisionSessionState.warning("On-device text recognition issue: ${error.message ?: "unknown error"}.")
        }
    }

    private fun Image.toBitmap(): Bitmap? {
        return try {
            val plane = planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * width
            val paddedWidth = width + rowPadding / pixelStride
            val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            padded.copyPixelsFromBuffer(buffer)
            val cropped = if (paddedWidth == width) padded else Bitmap.createBitmap(padded, 0, 0, width, height)
            if (cropped !== padded) padded.recycle()
            cropped
        } catch (_: Exception) {
            null
        }
    }

    private fun releaseCapture(markStopped: Boolean = false) {
        if (!isReleasing.compareAndSet(false, true)) return
        try {
            projectionCallback?.let { callback -> projection?.unregisterCallback(callback) }
            virtualDisplay?.release()
            virtualDisplay = null
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
            imageReader = null
            projection?.stop()
            projection = null
            recognizer?.close()
            recognizer = null
            isOcrInFlight.set(false)
            workerThread?.quitSafely()
            workerThread = null
            workerHandler = null
        } catch (_: Exception) {
        } finally {
            if (markStopped) VisionSessionState.stopped()
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
            isReleasing.set(false)
        }
    }

    override fun onDestroy() {
        releaseCapture(markStopped = VisionSessionState.isRunning.value)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.rembrandt.VISION_START"
        const val ACTION_STOP = "com.example.rembrandt.VISION_STOP"
        const val ACTION_PAUSE = "com.example.rembrandt.VISION_PAUSE"
        const val ACTION_RESUME = "com.example.rembrandt.VISION_RESUME"
        const val EXTRA_RESULT_CODE = "vision_result_code"
        const val EXTRA_RESULT_DATA = "vision_result_data"
        private const val CHANNEL_ID = "rembrandt_vision_capture"
        private const val NOTIFICATION_ID = 8200
        private const val OCR_INTERVAL_MS = 1200L
    }
}
