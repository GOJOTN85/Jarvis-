package com.gojo.assistant.command

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Tiny natural-language clock. Deliberately rule based (no network, no AI) so
 * "remind me at 7" works offline and can be unit tested exactly.
 */
object TimeParser {

    private val clock = Regex("""(\d{1,2})[:.](\d{2})\s*(am|pm)?""")
    private val hourOnly = Regex("""(\d{1,2})\s*(am|pm)""")
    private val bareHour = Regex("""\b(?:at|ku|kku)\s*(\d{1,2})\b""")
    private val suffixHour = Regex("""\b(\d{1,2})\s*(?:ku|kku|maniku|manikku|o'?clock|oclock)\b""")
    private val inMinutes = Regex("""in\s+(\d{1,3})\s*(minute|min|minutes)""")
    private val inHours = Regex("""in\s+(\d{1,2})\s*(hour|hours|hr)""")
    private val tomorrow = Regex("""\b(tomorrow|naalai|naaliku|நாளை)\b""")
    private val tonight = Regex("""\b(tonight|night|iravu)\b""")
    private val daily = Regex("""\b(daily|every day|everyday|everyday|roz|thirumba)\b""")

    data class Parsed(val at: Long, val daily: Boolean, val matchedText: String)

    fun isDaily(text: String): Boolean = daily.containsMatchIn(text.lowercase())

    fun parse(text: String, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Parsed? {
        val t = text.lowercase()

        inMinutes.find(t)?.let { m ->
            val mins = m.groupValues[1].toIntOrNull() ?: return null
            return Parsed(nowMillis + mins * 60_000L, false, m.value)
        }
        inHours.find(t)?.let { m ->
            val hours = m.groupValues[1].toIntOrNull() ?: return null
            return Parsed(nowMillis + hours * 3_600_000L, false, m.value)
        }

        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        var hour = -1
        var minute = 0
        var matched = ""

        val c = clock.find(t)
        val h = hourOnly.find(t)
        val b = bareHour.find(t)
        val sfx = suffixHour.find(t)
        when {
            c != null -> {
                hour = c.groupValues[1].toIntOrNull() ?: -1
                minute = c.groupValues[2].toIntOrNull() ?: 0
                matched = c.value
                val suffix = c.groupValues[3]
                if (suffix == "pm" && hour < 12) hour += 12
                if (suffix == "am" && hour == 12) hour = 0
            }
            h != null -> {
                hour = h.groupValues[1].toIntOrNull() ?: -1
                matched = h.value
                if (h.groupValues[2] == "pm" && hour < 12) hour += 12
                if (h.groupValues[2] == "am" && hour == 12) hour = 0
            }
            b != null -> {
                hour = b.groupValues[1].toIntOrNull() ?: -1
                matched = b.value
            }
            sfx != null -> {
                hour = sfx.groupValues[1].toIntOrNull() ?: -1
                matched = sfx.value
            }
        }

        if (hour !in 0..23) return null
        if (minute !in 0..59) return null

        var date: LocalDate = now.toLocalDate()
        if (tomorrow.containsMatchIn(t)) date = date.plusDays(1)
        // A bare small hour with "night"/evening wording means PM.
        if (hour in 1..11 && (tonight.containsMatchIn(t) || now.hour >= 12)) hour += 12

        var at: ZonedDateTime = ZonedDateTime.of(LocalDateTime.of(date, LocalTime.of(hour, minute)), zone)
        if (!tomorrow.containsMatchIn(t) && at.toInstant().toEpochMilli() <= nowMillis) {
            at = at.plusDays(1)
        }
        return Parsed(at.toInstant().toEpochMilli(), isDaily(t), matched)
    }

    fun format(atMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val z = Instant.ofEpochMilli(atMillis).atZone(zone)
        val today = LocalDate.now(zone)
        val day = when (z.toLocalDate()) {
            today -> "today"
            today.plusDays(1) -> "tomorrow"
            else -> z.toLocalDate().toString()
        }
        return "$day at %02d:%02d".format(z.hour, z.minute)
    }
}
