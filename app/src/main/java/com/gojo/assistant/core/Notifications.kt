package com.gojo.assistant.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.gojo.assistant.R

object Notifications {
    const val CHANNEL_ASSISTANT = "gojo_assistant"
    const val CHANNEL_REMINDERS = "gojo_reminders"
    const val ID_LISTENING = 1001
    const val ID_OVERLAY = 1002
    const val ID_SCREEN = 1003
    const val ID_REMINDER = 2000

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ASSISTANT,
                context.getString(R.string.channel_assistant),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Listening, floating bubble and screen sharing state" }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDERS,
                context.getString(R.string.channel_reminders),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Reminders you asked GOJO to keep" }
        )
    }

    fun ongoing(context: Context, channel: String, title: String, text: String): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    fun reminder(context: Context, title: String, text: String): Notification =
        NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
}
