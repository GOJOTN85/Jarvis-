package com.gojo.assistant.command

enum class SettingsTarget { WIFI, BLUETOOTH, SOUND, DISPLAY, NOTIFICATIONS, WIFI_PANEL, DATA_USAGE, APPS, ACCESSIBILITY, BATTERY, LOCATION, HOME_SETTINGS }

enum class ContentKind { CAPTION, HASHTAGS, SCRIPT, REEL, YOUTUBE_DESCRIPTION, POST, IDEA, IMAGE_PROMPT }

/**
 * Everything GOJO can *do* is one of these. The AI never emits free-form code: it
 * either answers in text, or the local parser maps a sentence onto a typed command.
 */
sealed interface Command {
    val label: String

    /** Actions with consequences ask first (see Settings.confirmSensitive). */
    val needsConfirmation: Boolean get() = false

    data class OpenApp(val query: String) : Command { override val label = "Open $query" }
    data class OpenSettings(val target: SettingsTarget) : Command { override val label = "Open ${target.name.lowercase()} settings" }
    data object Home : Command { override val label = "Go home" }
    data object Back : Command { override val label = "Go back" }
    data class Scroll(val forward: Boolean) : Command { override val label = if (forward) "Scroll down" else "Scroll up" }
    data class Volume(val percent: Int?, val deltaUp: Boolean?) : Command { override val label = "Adjust volume" }
    data class Flashlight(val on: Boolean) : Command { override val label = if (on) "Torch on" else "Torch off" }
    data object Battery : Command { override val label = "Battery status" }
    data object Network : Command { override val label = "Network status" }
    data object DeviceInfo : Command { override val label = "Device info" }
    data class SetAlarm(val hour: Int, val minute: Int) : Command { override val label = "Set alarm" }
    data class Remind(val text: String, val at: Long, val daily: Boolean) : Command { override val label = "Set reminder" }
    data object ListReminders : Command { override val label = "List reminders" }
    data object ReadScreen : Command { override val label = "Read the screen" }
    data class TapText(val text: String) : Command {
        override val label = "Tap \"$text\""
        override val needsConfirmation = true
    }
    data class TypeText(val text: String) : Command {
        override val label = "Type \"$text\""
        override val needsConfirmation = true
    }
    data class Remember(val text: String) : Command { override val label = "Remember" }
    data class Forget(val query: String) : Command {
        override val label = "Forget \"$query\""
        override val needsConfirmation = true
    }
    data object Recall : Command { override val label = "Search memory" }
    data class CreateContent(val kind: ContentKind, val topic: String) : Command { override val label = "Draft ${kind.name.lowercase()}" }
    data object Recents : Command { override val label = "Open recent apps" }
    data object NotificationShade : Command { override val label = "Open notifications" }
    data object QuickSettings : Command { override val label = "Open quick settings" }
    data class VisionAsk(val question: String) : Command { override val label = "Look at what GOJO sees" }
    data object WhoIsThis : Command { override val label = "Identify who is in view" }
    data object Status : Command { override val label = "Status" }
    data object Help : Command { override val label = "Help" }
    data class Chat(val text: String) : Command { override val label = "Ask GOJO" }
}

/** What actually happened, including whether a permission blocked us. */
data class CommandResult(
    val command: Command,
    val ok: Boolean,
    val message: String,
    val speakable: String = message,
    val needsPermission: PermissionKind? = null,
)

enum class PermissionKind { MIC, NOTIFICATIONS, OVERLAY, ACCESSIBILITY, SCREEN_CAPTURE, EXACT_ALARM, NONE }
