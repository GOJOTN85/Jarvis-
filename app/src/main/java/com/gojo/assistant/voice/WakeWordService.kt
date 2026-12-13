package com.gojo.assistant.voice

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.gojo.assistant.core.Notifications
import com.gojo.assistant.core.DeviceProbe

/**
 * Always-on wake word. This is the honest implementation: a foreground service with
 * a visible notification that re-arms the platform speech recognizer in a loop and
 * only *then* hands the words to the app.
 *
 * Limitations (documented in FEATURE_STATUS.md): it costs battery, some OEMs kill it,
 * recognition accuracy depends on the device's speech service, and continuous audio
 * capture is never silent — the notification is always visible while it runs.
 */
class WakeWordService : Service() {

    private var listener: VoiceListener? = null
    private var wakeWord = "gojo"
    private var language = "auto"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as com.gojo.assistant.GojoApp
        wakeWord = app.container.settings.value.wakeWord
        language = app.container.settings.value.language
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = true
        startForeground(
            Notifications.ID_LISTENING,
            Notifications.ongoing(
                this,
                Notifications.CHANNEL_ASSISTANT,
                "GOJO is listening for \"$wakeWord\"",
                "Tap GOJO to stop. Microphone stays on while this shows.",
            ),
        )
        if (!DeviceProbe.hasMic(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        arm()
        return START_STICKY
    }

    private fun arm() {
        listener?.stop()
        listener = VoiceListener(
            this,
            onPartial = {},
            onResult = { text ->
                if (text.lowercase().contains(wakeWord)) {
                    val open = Intent(this, com.gojo.assistant.MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        putExtra(com.gojo.assistant.MainActivity.EXTRA_START_VOICE, true)
                        putExtra(com.gojo.assistant.MainActivity.EXTRA_QUERY, stripWake(text))
                    }
                    startActivity(open)
                }
                if (running) arm()
            },
            onError = { if (running) handler.postDelayed({ arm() }, 1200) },
            onListeningChanged = {},
        )
        listener?.start(language)
    }

    private fun stripWake(text: String): String =
        text.replace(Regex("(?i)(hey |ok )?${Regex.escape(wakeWord)}[,! ]*"), "").trim()

    private val handler = Handler(Looper.getMainLooper())

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        listener?.stop()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var running = false
            private set

        fun start(context: Context) {
            running = true
            val intent = Intent(context, WakeWordService::class.java)
            runCatching { context.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            running = false
            runCatching { context.stopService(Intent(context, WakeWordService::class.java)) }
        }
    }
}
