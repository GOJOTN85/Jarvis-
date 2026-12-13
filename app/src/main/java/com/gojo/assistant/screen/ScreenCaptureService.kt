package com.gojo.assistant.screen

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.gojo.assistant.GojoApp
import com.gojo.assistant.core.Notifications

/**
 * Screen sharing for OCR. Only ever starts from an explicit user tap on the
 * MediaProjection consent dialog, always shows an ongoing notification, and the
 * captured frame is OCR'd on-device and then discarded.
 */
class ScreenCaptureService : Service() {

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var width = 0
    private var height = 0
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            Notifications.ID_SCREEN,
            Notifications.ongoing(
                this,
                Notifications.CHANNEL_ASSISTANT,
                "GOJO is reading this screen",
                "OCR happens on your phone. Stop it from GOJO whenever you like.",
            ),
        )

        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CAPTURE -> {
                if (projection != null) capture() else stopSelf()
                return START_STICKY
            }
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        if (projection == null && data != null && resultCode == Activity.RESULT_OK) {
            startProjection(resultCode, data)
        }
        return START_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        val manager = getSystemService(MediaProjectionManager::class.java) ?: run { stopSelf(); return }
        val media = runCatching { manager.getMediaProjection(resultCode, data) }.getOrNull()
        if (media == null) {
            stopSelf()
            return
        }
        projection = media
        media.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                ScreenTextBus.markCapturing(false)
                stopSelf()
            }
        }, handler)

        val metrics = resources.displayMetrics
        width = metrics.widthPixels
        height = metrics.heightPixels
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = imageReader
        display = media.createVirtualDisplay(
            "gojo-screen",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface,
            null,
            handler,
        )
        ScreenTextBus.markCapturing(true)
        imageReader.setOnImageAvailableListener({ capture() }, handler)
        handler.postDelayed({ capture() }, 400)
    }

    private fun capture() {
        val image = runCatching { reader?.acquireLatestImage() }.getOrNull() ?: return
        try {
            val plane = image.planes.firstOrNull() ?: return
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val rowPadding = rowStride - pixelStride * width
            var bitmap = Bitmap.createBitmap(
                width + rowPadding / pixelStride.coerceAtLeast(1),
                height,
                Bitmap.Config.ARGB_8888,
            )
            bitmap.copyPixelsFromBuffer(plane.buffer)
            if (bitmap.width != width) {
                val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, height)
                bitmap.recycle()
                bitmap = cropped
            }
            val container = (applicationContext as GojoApp).container
            val snapshot = bitmap
            container.screen.recognize(snapshot) { text ->
                ScreenTextBus.publish(text)
                snapshot.recycle()
            }
        } catch (_: Exception) {
            // A dropped frame is not fatal: the next ACTION_CAPTURE retries.
        } finally {
            image.close()
        }
    }

    override fun onDestroy() {
        display?.release()
        reader?.close()
        projection?.stop()
        reader = null
        display = null
        projection = null
        ScreenTextBus.markCapturing(false)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "result_data"
        const val ACTION_CAPTURE = "com.gojo.assistant.SCREEN_CAPTURE"
        const val ACTION_STOP = "com.gojo.assistant.SCREEN_STOP"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            runCatching { context.startForegroundService(intent) }
        }

        fun captureNow(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).setAction(ACTION_CAPTURE)
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
            ScreenTextBus.markCapturing(false)
        }
    }
}
