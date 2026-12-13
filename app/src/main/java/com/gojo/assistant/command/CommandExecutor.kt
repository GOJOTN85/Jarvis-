package com.gojo.assistant.command

import android.content.Context
import com.gojo.assistant.accessibility.GojoAccessibilityService
import com.gojo.assistant.ai.GeminiProvider
import com.gojo.assistant.core.DeviceProbe
import com.gojo.assistant.core.GojoSettings
import com.gojo.assistant.data.GojoDatabase
import com.gojo.assistant.data.MemoryItem
import com.gojo.assistant.device.DeviceController
import com.gojo.assistant.reminder.ReminderScheduler
import com.gojo.assistant.screen.ScreenTextBus

/**
 * Runs a parsed [Command] against real Android APIs and reports honestly what
 * happened, including "you need to grant X first".
 */
class CommandExecutor(
    private val context: Context,
    private val db: GojoDatabase,
    private val settings: GojoSettings,
    private val reminders: ReminderScheduler,
    @Suppress("unused") private val ai: GeminiProvider,
) {
    private val device = DeviceController(context)

    private fun ok(command: Command, message: String, speak: String = message) =
        CommandResult(command, true, message, speak)

    private fun fail(command: Command, message: String) =
        CommandResult(command, false, message)

    private fun blocked(command: Command, kind: PermissionKind, message: String) =
        CommandResult(command, false, message, needsPermission = kind)

    private fun requireAccessibility(command: Command): CommandResult? =
        if (DeviceProbe.accessibilityEnabled(context)) null
        else blocked(
            command,
            PermissionKind.ACCESSIBILITY,
            "That needs GOJO screen access. Turn it on in Settings → Accessibility.",
        )

    suspend fun execute(command: Command): CommandResult = when (command) {
        is Command.OpenApp -> {
            val match = device.launchApp(command.query)
            if (match != null) {
                ok(command, "Opening ${match.first}.")
            } else {
                val suggestions = device.installedApps()
                    .filter { it.first.contains(command.query, ignoreCase = true) }
                    .take(3)
                    .joinToString(", ") { it.first }
                fail(
                    command,
                    if (suggestions.isNotBlank()) "I could not find \"${command.query}\". Did you mean $suggestions?"
                    else "No installed app matches \"${command.query}\"."
                )
            }
        }

        is Command.OpenSettings -> ok(command, device.openSettings(command.target))

        Command.Home -> {
            requireAccessibility(command) ?: if (GojoAccessibilityService.home()) ok(command, "Home.")
            else fail(command, "Could not go home.")
        }

        Command.Back -> {
            requireAccessibility(command) ?: if (GojoAccessibilityService.back()) ok(command, "Back.")
            else fail(command, "Could not go back.")
        }

        is Command.Scroll -> {
            requireAccessibility(command) ?: if (GojoAccessibilityService.scroll(command.forward)) {
                ok(command, if (command.forward) "Scrolled down." else "Scrolled up.")
            } else fail(command, "Nothing on this screen can scroll.")
        }

        is Command.Volume -> ok(
            command,
            when {
                command.percent != null -> device.setVolumePercent(command.percent)
                command.deltaUp != null -> device.bumpVolume(command.deltaUp)
                else -> device.bumpVolume(true)
            }
        )

        is Command.Flashlight -> ok(command, device.setTorch(command.on))
        Command.Battery -> ok(command, device.batteryLine())
        Command.Network -> ok(command, device.networkLine())
        Command.DeviceInfo -> ok(command, device.deviceLine())

        is Command.SetAlarm -> ok(command, device.setAlarm(command.hour, command.minute))

        is Command.Remind -> {
            if (command.at <= 0L) {
                fail(command, "When should I remind you? Try \"remind me to ${command.text} at 7 pm\".")
            } else {
                reminders.schedule(command.text, command.at, command.daily)
                val whenText = if (command.daily) "every day from ${TimeParser.format(command.at)}"
                else TimeParser.format(command.at)
                ok(command, "Reminder set: ${command.text} — $whenText.")
            }
        }

        Command.ListReminders -> {
            val pending = db.reminderDao().allPending()
            if (pending.isEmpty()) ok(command, "No pending reminders.")
            else ok(
                command,
                "You have ${pending.size} reminder(s):\n" + pending.take(8).joinToString("\n") {
                    "• ${it.title} — ${TimeParser.format(it.triggerAt)}${if (it.repeatDaily) " (daily)" else ""}"
                },
            )
        }

        Command.ReadScreen -> {
            val viaAccessibility = GojoAccessibilityService.readScreen()
            val text = viaAccessibility.ifBlank { ScreenTextBus.lastText }
            when {
                text.isNotBlank() -> ok(
                    command,
                    text.take(1200),
                    speak = "Here is what is on screen. " + text.take(300),
                )
                DeviceProbe.accessibilityEnabled(context) -> fail(
                    command,
                    "I could not read this screen. Some apps (banking, DRM video) block accessibility for security."
                )
                else -> blocked(
                    command,
                    PermissionKind.ACCESSIBILITY,
                    "Turn on GOJO screen access to read screens, or use the screen-share button to OCR a screenshot.",
                )
            }
        }

        is Command.TapText -> {
            requireAccessibility(command) ?: when {
                GojoAccessibilityService.click(command.text) -> ok(command, "Tapped \"${command.text}\".")
                else -> fail(command, "I cannot see \"${command.text}\" on this screen.")
            }
        }

        is Command.TypeText -> {
            requireAccessibility(command) ?: when {
                GojoAccessibilityService.type(command.text) -> ok(command, "Typed it into the focused field.")
                else -> fail(command, "No text field is ready for typing.")
            }
        }

        is Command.Remember -> {
            db.memoryDao().insert(MemoryItem(text = command.text))
            ok(command, "Saved to memory: ${command.text}")
        }

        Command.Recall -> {
            val items = db.memoryDao().recent(15)
            if (items.isEmpty()) ok(command, "My memory is empty. Say \"remember …\" to add something.")
            else ok(command, "Here is what I remember:\n" + items.joinToString("\n") { "• ${it.text}" })
        }

        is Command.Forget -> {
            val hits = db.memoryDao().search(command.query)
            if (hits.isEmpty()) fail(command, "I have nothing matching \"${command.query}\".")
            else {
                hits.forEach { db.memoryDao().delete(it.id) }
                ok(command, "Forgot ${hits.size} item(s) matching \"${command.query}\".")
            }
        }

        Command.Recents -> {
            requireAccessibility(command) ?: if (GojoAccessibilityService.recents()) ok(command, "Recent apps.")
            else fail(command, "Could not open recents.")
        }

        Command.NotificationShade -> {
            requireAccessibility(command) ?: if (GojoAccessibilityService.notifications()) {
                ok(command, "Notifications pulled down.")
            } else fail(command, "This Android version blocks that from here. Swipe down yourself.")
        }

        Command.QuickSettings -> {
            requireAccessibility(command) ?: if (GojoAccessibilityService.quickSettings()) {
                ok(command, "Quick settings open.")
            } else fail(command, "This Android version blocks that from here. Swipe down with two fingers.")
        }

        is Command.VisionAsk, Command.WhoIsThis -> fail(command, "That one is answered with the camera.")

        Command.Status -> ok(
            command,
            listOf(device.batteryLine(), device.networkLine(), device.deviceLine()).joinToString(" "),
        )

        Command.Help -> ok(command, HELP)

        is Command.CreateContent, is Command.Chat ->
            fail(command, "That one is answered by the assistant.")
    }

    private val HELP = """
        Things I can do on this device:
        • "open youtube", "whatsapp open pannu"
        • "wifi settings", "bluetooth settings", "sound settings"
        • "torch on", "volume 40", "increase volume"
        • "battery evlo", "network status", "device info"
        • "remind me to study at 7 pm", "daily reminder at 6:30 am", "show my reminders"
        • "read the screen", "tap Send", "scroll down", "go back"
        • "remember my wifi password is in the blue notebook"
        • "caption for my gym reel", "hashtags about filter coffee"
        • "set alarm 6:30 am"
        Anything else goes to the AI (needs a Gemini key and internet).
    """.trimIndent()
}
