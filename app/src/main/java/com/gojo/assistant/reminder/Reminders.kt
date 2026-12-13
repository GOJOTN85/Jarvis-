package com.gojo.assistant.reminder

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gojo.assistant.GojoApp
import com.gojo.assistant.core.DeviceProbe
import com.gojo.assistant.core.Notifications
import com.gojo.assistant.data.Reminder
import com.gojo.assistant.data.ReminderDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Reminders ride on AlarmManager (fires on time, even in Doze with the inexact
 * fallback) and are re-armed after reboot. A 15-minute WorkManager sweep is the
 * safety net if an alarm is ever dropped by an aggressive OEM battery manager.
 */
class ReminderScheduler(private val context: Context, private val dao: ReminderDao) {

    suspend fun schedule(title: String, atMillis: Long, daily: Boolean): Reminder {
        val reminder = Reminder(title = title, triggerAt = atMillis, repeatDaily = daily)
        val id = dao.insert(reminder)
        arm(reminder.copy(id = id))
        sweepLater()
        return reminder.copy(id = id)
    }

    suspend fun cancel(id: Long) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        alarm?.cancel(pendingIntent(id))
        dao.delete(id)
    }

    suspend fun rescheduleAll() {
        dao.allPending().forEach(::arm)
        sweepLater()
    }

    private fun arm(reminder: Reminder) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(reminder.id)
        val exact = DeviceProbe.canScheduleExactAlarms(context)
        runCatching {
            if (exact) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pi)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pi)
            }
        }.onFailure {
            alarm.set(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pi)
        }
    }

    private fun pendingIntent(id: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ACTION_FIRE)
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun sweepLater() {
        val request = PeriodicWorkRequestBuilder<ReminderSweepWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .build()
        runCatching {
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(SWEEP_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }

    companion object {
        const val ACTION_FIRE = "com.gojo.assistant.REMINDER_FIRE"
        const val EXTRA_ID = "reminder_id"
        const val SWEEP_WORK = "gojo_reminder_sweep"

        fun showNotification(context: Context, id: Long, title: String, text: String) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (!DeviceProbe.hasNotifications(context)) return
            manager.notify(Notifications.ID_REMINDER + (id % 500).toInt(), Notifications.reminder(context, title, text))
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_FIRE) return
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_ID, -1L)
        if (id <= 0) return
        val pending = goAsync()
        val app = context.applicationContext as? GojoApp ?: run { pending.finish(); return }
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = app.container.db.reminderDao()
                val reminder = dao.byId(id)
                if (reminder != null) {
                    ReminderScheduler.showNotification(context, id, "GOJO reminder", reminder.title)
                    if (reminder.repeatDaily) {
                        val next = reminder.triggerAt + TimeUnit.DAYS.toMillis(1)
                        dao.reschedule(id, next)
                        app.container.reminders.rescheduleAll()
                    } else {
                        dao.markDone(id)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? GojoApp ?: return
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.reminders.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }
}

/** Safety net: catches reminders whose alarm was dropped. */
class ReminderSweepWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? GojoApp ?: return Result.success()
        val dao = app.container.db.reminderDao()
        val now = System.currentTimeMillis()
        dao.due(now).forEach { reminder ->
            ReminderScheduler.showNotification(applicationContext, reminder.id, "GOJO reminder", reminder.title)
            if (reminder.repeatDaily) {
                dao.reschedule(reminder.id, reminder.triggerAt + TimeUnit.DAYS.toMillis(1))
            } else {
                dao.markDone(reminder.id)
            }
        }
        return Result.success()
    }
}
