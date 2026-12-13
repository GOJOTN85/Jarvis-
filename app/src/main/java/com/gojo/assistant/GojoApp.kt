package com.gojo.assistant

import android.app.Application
import com.gojo.assistant.ai.GeminiProvider
import com.gojo.assistant.command.CommandExecutor
import com.gojo.assistant.core.GojoSettings
import com.gojo.assistant.core.Notifications
import com.gojo.assistant.data.GojoDatabase
import com.gojo.assistant.reminder.ReminderScheduler
import com.gojo.assistant.screen.ScreenUnderstanding

/**
 * Manual dependency container. Small enough that a full DI framework would only
 * add build time and APK weight.
 */
class GojoContainer(app: Application) {
    val settings = GojoSettings(app)
    val db = GojoDatabase.build(app)
    val ai = GeminiProvider()
    val reminders = ReminderScheduler(app, db.reminderDao())
    val executor = CommandExecutor(app, db, settings, reminders, ai)
    val screen = ScreenUnderstanding(app, settings)
}

class GojoApp : Application() {
    lateinit var container: GojoContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = GojoContainer(this)
        Notifications.ensureChannels(this)
    }
}

val Application.gojo: GojoContainer
    get() = (this as GojoApp).container
