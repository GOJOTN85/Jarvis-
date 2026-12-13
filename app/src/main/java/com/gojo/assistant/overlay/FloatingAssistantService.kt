package com.gojo.assistant.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.gojo.assistant.MainActivity
import com.gojo.assistant.core.Notifications

/**
 * User-toggled floating bubble. Long-press hides it, tap opens GOJO, drag moves it.
 * It refuses to start without the overlay permission and stops itself if the
 * permission is revoked.
 */
class FloatingAssistantService : Service() {

    private var windowManager: WindowManager? = null
    private var bubble: View? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            Notifications.ID_OVERLAY,
            Notifications.ongoing(
                this,
                Notifications.CHANNEL_ASSISTANT,
                "GOJO bubble is on",
                "Drag to move, tap to talk, long-press to hide.",
            ),
        )
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubble == null) show()
        return START_STICKY
    }

    private fun show() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm

        val size = (60 * resources.displayMetrics.density).toInt()
        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            colors = intArrayOf(Color.parseColor("#4F7BFF"), Color.parseColor("#8B5CF6"))
            gradientType = GradientDrawable.LINEAR_GRADIENT
            setStroke((2 * resources.displayMetrics.density).toInt(), Color.parseColor("#9FD0FF"))
        }
        val label = TextView(this).apply {
            text = "G"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            background = circle
        }
        val container = FrameLayout(this).apply { addView(label, size, size) }

        val lp = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - size - 24
            y = resources.displayMetrics.heightPixels / 2
        }

        var startX = 0
        var startY = 0
        var startTouchX = 0f
        var startTouchY = 0f
        var dragging = false

        container.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    startTouchX = event.rawX
                    startTouchY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - startTouchX).toInt()
                    val dy = (event.rawY - startTouchY).toInt()
                    if (kotlin.math.abs(dx) > 12 || kotlin.math.abs(dy) > 12) dragging = true
                    lp.x = startX + dx
                    lp.y = startY + dy
                    runCatching { wm.updateViewLayout(view, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) openAssistant()
                    true
                }
                else -> false
            }
        }
        container.setOnLongClickListener {
            stopSelf()
            true
        }

        runCatching { wm.addView(container, lp) }
            .onFailure { stopSelf() }
        bubble = container
        params = lp
    }

    private fun openAssistant() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_START_VOICE, true)
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        bubble?.let { view -> runCatching { windowManager?.removeView(view) } }
        bubble = null
        running = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        var running = false
            private set

        fun start(context: Context) {
            running = true
            runCatching { context.startForegroundService(Intent(context, FloatingAssistantService::class.java)) }
        }

        fun stop(context: Context) {
            running = false
            runCatching { context.stopService(Intent(context, FloatingAssistantService::class.java)) }
        }
    }
}
