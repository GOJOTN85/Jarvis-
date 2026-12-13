package com.gojo.assistant.command

import java.time.Instant
import java.time.ZoneId

/**
 * Deterministic, offline-first interpreter for the commands the device can actually
 * perform. Anything it does not recognise becomes [Command.Chat] and goes to the AI.
 * Order matters: specific intents are tested before the generic "open X" rule.
 */
object CommandParser {

    private val wakePrefix = Regex("""^(?:(?:hey|ok|okay|hi)\s+)?(?:gojo|jarvis)\b[,! ]*""")
    private val loudReasons = Regex("""\b(please|kindly|for me|now dada)\b""")

    private val edgePunctuation = Regex("""^[!?.,;:\"'\s]+|[!?.,;:\"'\s]+$""")

    fun normalise(raw: String): String =
        raw.trim().lowercase()
            .replace(Regex("""\s+"""), " ")
            .replace(wakePrefix, "")
            .replace(loudReasons, " ")
            .replace(edgePunctuation, "")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun has(text: String, vararg keys: String) = keys.any { text.contains(it) }
    private fun starts(text: String, vararg keys: String) = keys.any { text.startsWith(it) }

    fun parse(raw: String, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Command {
        val t = normalise(raw)
        if (t.isBlank()) return Command.Chat(raw.trim())
        val time = TimeParser.parse(t, now, zone)

        // ---- reminders -------------------------------------------------------
        if (has(t, "remind", "reminder", "nyabagam", "ninaivu", "நினைவூட்டு")) {
            if (has(t, "list", "show", "pending", "what are my", "enna irukku")) return Command.ListReminders
            val body = reminderBody(t)
            return Command.Remind(
                text = body.ifBlank { "Reminder" },
                at = time?.at ?: 0L,
                daily = time?.daily ?: TimeParser.isDaily(t),
            )
        }
        if (has(t, "my reminders", "list reminders", "pending reminders")) return Command.ListReminders

        // ---- alarms ----------------------------------------------------------
        if (has(t, "alarm", "alaram")) {
            if (time == null) return Command.Chat("Set an alarm for what time?")
            val z = Instant.ofEpochMilli(time.at).atZone(zone)
            return Command.SetAlarm(z.hour, z.minute)
        }

        // ---- vision ----------------------------------------------------------
        if (Regex("""who('?s| is) (this|that)""").containsMatchIn(t)) return Command.WhoIsThis
        val visionPhrase = Regex(
            """what (do|can) you see|look at (this|me)|look around|what am i doing|read what you see|what is this|enna theriyudhu|enna paakura|ennai paaru|idhu enna"""
        )
        if (visionPhrase.containsMatchIn(t)) return Command.VisionAsk(raw.trim())

        // ---- system panels ----------------------------------------------------
        if (has(t, "recent apps", "recents", "recent tasks", "switch app")) return Command.Recents
        if (has(t, "notification shade", "notification panel", "pull down notifications", "notifications panel")) {
            return Command.NotificationShade
        }
        if (has(t, "quick settings", "control centre", "control center", "toggle panel")) return Command.QuickSettings

        // ---- screen reading --------------------------------------------------
        val readScreen = Regex("""(read|describe|summari[sz]e).*(screen|page)|screen la enna|enna irukku|indha screen|what(?:'s| is).*(on )?(the )?screen|screen paaru""")
            .containsMatchIn(t)
        if (readScreen) return Command.ReadScreen

        // ---- accessibility actions ------------------------------------------
        Regex("""^(?:tap|click|press) (?:on )?(.+)$""").find(t)?.let { m ->
            val label = m.groupValues[1].trim().takeIf { it.isNotBlank() }
            if (label != null) return Command.TapText(label)
        }
        Regex("""^(.+?) (?:tap|click) (?:pannu|panu)$""").find(t)?.let { m ->
            val label = m.groupValues[1].trim()
            if (label.isNotBlank()) return Command.TapText(label)
        }
        Regex("""^type (.+?)(?: in .*)?$""").find(t)?.let { m ->
            val text = m.groupValues[1].trim()
            if (text.isNotBlank()) return Command.TypeText(text)
        }
        if (has(t, "scroll")) return Command.Scroll(forward = !has(t, "up", "mele"))
        if (has(t, "go back", "back po", "back pannu", "previous screen") || t == "back") return Command.Back
        if (has(t, "home screen", "go home", "home ku", "veetuku", "main screen") || t == "home") return Command.Home

        // ---- device toggles --------------------------------------------------
        if (Regex("""\b(torch|flashlight)\b""").containsMatchIn(t) || Regex("""^light (on|off)$""").containsMatchIn(t)) {
            val off = has(t, "off", "off pannu", "nirthu", "band")
            val on = has(t, "on", "on pannu", "vai", "vaipadu", "start") || !off
            return Command.Flashlight(on = !off && on)
        }

        // ---- volume ----------------------------------------------------------
        if (has(t, "volume", "satham", "sound level")) {
            val percent = Regex("""(\d{1,3})\s*%?""").find(t)?.groupValues?.get(1)?.toIntOrNull()
            if (has(t, "mute", "silent", "ammaidhi")) return Command.Volume(0, null)
            if (has(t, "max", "full", "maximum")) return Command.Volume(100, null)
            val up = has(t, "up", "increase", "kootu", "adhigam", "raise", "louder")
            val down = has(t, "down", "decrease", "kammi", "lower", "quieter")
            return Command.Volume(percent?.coerceIn(0, 100), if (up) true else if (down) false else null)
        }

        // ---- system navigation to settings ----------------------------------
        val settingsWord = has(t, "settings", "setting", "screen open", "open pannu", "setup")
        if (settingsWord || starts(t, "open ")) {
            val target = when {
                has(t, "bluetooth") -> SettingsTarget.BLUETOOTH
                has(t, "wifi", "wi-fi", "wireless") -> SettingsTarget.WIFI
                has(t, "sound", "ringtone", "vibration") -> SettingsTarget.SOUND
                has(t, "display", "brightness", "screen timeout") -> SettingsTarget.DISPLAY
                has(t, "notification") -> SettingsTarget.NOTIFICATIONS
                has(t, "accessibility") -> SettingsTarget.ACCESSIBILITY
                has(t, "location", "gps") -> SettingsTarget.LOCATION
                has(t, "data usage", "mobile data") -> SettingsTarget.DATA_USAGE
                has(t, "app info", "applications", "apps installed") -> SettingsTarget.APPS
                has(t, "battery") -> SettingsTarget.BATTERY
                else -> null
            }
            if (target != null) return Command.OpenSettings(target)
        }

        // ---- read-only device answers ---------------------------------------
        if (has(t, "battery", "charge level", "battery evlo", "charge evlo")) return Command.Battery
        if (has(t, "network", "internet", "connection", "wifi status", "online")) {
            if (!starts(t, "open")) return Command.Network
        }
        if (has(t, "device info", "phone info", "device details", "system status", "status")) return Command.Status

        // ---- memory ----------------------------------------------------------
        Regex("""^(?:remember|note|save) (?:that )?(.+)$""").find(t)?.let { m ->
            return Command.Remember(m.groupValues[1].trim())
        }
        if (has(t, "what do you remember", "my memories", "recall", "memory list")) return Command.Recall
        Regex("""^forget (.+)$""").find(t)?.let { m -> return Command.Forget(m.groupValues[1].trim()) }

        // ---- content studio --------------------------------------------------
        val contentKind = when {
            has(t, "hashtag") -> ContentKind.HASHTAGS
            has(t, "caption") -> ContentKind.CAPTION
            has(t, "reel idea", "reels") -> ContentKind.REEL
            has(t, "script") -> ContentKind.SCRIPT
            has(t, "youtube description", "video description") -> ContentKind.YOUTUBE_DESCRIPTION
            has(t, "post about", "draft a post", "write a post") -> ContentKind.POST
            has(t, "image prompt", "prompt for image") -> ContentKind.IMAGE_PROMPT
            has(t, "content idea", "ideas for") -> ContentKind.IDEA
            else -> null
        }
        if (contentKind != null) {
            val topic = Regex("""(?:about|for|on|pathi|பற்றி)\s+(.+)$""").find(t)
                ?.groupValues?.get(1)?.trim().orEmpty()
            return Command.CreateContent(contentKind, topic)
        }

        if (has(t, "help", "what can you do", "commands")) return Command.Help

        // ---- open an app -----------------------------------------------------
        Regex("""^(?:open|launch|start|run) (.+)$""").find(t)?.let { m ->
            return Command.OpenApp(cleanAppName(m.groupValues[1]))
        }
        Regex("""^(.+?) (?:open|tera|thira) (?:pannu|panu)?$""").find(t)?.let { m ->
            return Command.OpenApp(cleanAppName(m.groupValues[1]))
        }

        return Command.Chat(raw.trim())
    }

    private fun cleanAppName(raw: String): String =
        raw.replace(Regex("""\b(app|application|please|dada)\b"""), " ")
            .replace(edgePunctuation, "")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun reminderBody(text: String): String {
        var body = text
        body = body.replace(Regex("""\b(remind me|remind|reminder|nyabagam vai|nyabagam|ninaivu)\b"""), " ")
        body = body.replace(Regex("""\bto\b"""), " ")
        body = body.replace(Regex("""\b(at|by|in|on|ku|kku|maniku|manikku)\b.*$"""), " ")
        body = body.replace(Regex("""\b(tomorrow|today|daily|every day|naalai|night|tonight)\b"""), " ")
        body = body.replace(Regex("""\d{1,2}([:.]\d{2})?\s*(am|pm)?"""), " ")
        return body.replace(Regex("""\s+"""), " ").trim().trim('.', ',', '!')
    }
}
