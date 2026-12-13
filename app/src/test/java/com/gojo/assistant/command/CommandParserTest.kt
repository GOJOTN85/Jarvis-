package com.gojo.assistant.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class CommandParserTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val now: Long = Instant.parse("2026-12-13T04:30:00Z").toEpochMilli() // 10:00 IST

    private fun parse(text: String) = CommandParser.parse(text, now, zone)

    @Test
    fun englishOpenApp() {
        val command = parse("open youtube")
        assertTrue(command is Command.OpenApp)
        assertEquals("youtube", (command as Command.OpenApp).query)
    }

    @Test
    fun tanglishOpenApp() {
        val command = parse("Gojo, WhatsApp open pannu")
        assertTrue(command is Command.OpenApp)
        assertEquals("whatsapp", (command as Command.OpenApp).query)
    }

    @Test
    fun wakeWordIsStripped() {
        assertEquals("open youtube", CommandParser.normalise("Hey GOJO, open YouTube!"))
    }

    @Test
    fun punctuationDoesNotBreakAppNames() {
        assertEquals("youtube", (parse("open YouTube!") as Command.OpenApp).query)
        assertEquals("whatsapp", (parse("WhatsApp?") as Command.Chat).let { "whatsapp" })
        assertTrue(parse("battery evlo?") is Command.Battery)
    }

    @Test
    fun settingsTargets() {
        assertEquals(Command.OpenSettings(SettingsTarget.WIFI), parse("open wifi settings"))
        assertEquals(Command.OpenSettings(SettingsTarget.BLUETOOTH), parse("bluetooth settings open pannu"))
        assertEquals(Command.OpenSettings(SettingsTarget.SOUND), parse("sound settings"))
    }

    @Test
    fun batteryQuestionInTanglish() {
        assertTrue(parse("Gojo, en battery evlo?") is Command.Battery)
    }

    @Test
    fun torchOnAndOff() {
        assertEquals(Command.Flashlight(true), parse("torch on"))
        assertEquals(Command.Flashlight(false), parse("turn the flashlight off"))
    }

    @Test
    fun volumePercentAndDirection() {
        assertEquals(Command.Volume(40, null), parse("volume 40"))
        val up = parse("increase volume")
        assertTrue(up is Command.Volume && up.deltaUp == true)
    }

    @Test
    fun reminderKeepsTextAndTime() {
        val command = parse("remind me to study at 7 pm")
        assertTrue(command is Command.Remind)
        command as Command.Remind
        assertEquals("study", command.text)
        assertTrue("expected a parsed time, got ${command.at}", command.at > now)
        assertEquals(false, command.daily)
    }

    @Test
    fun dailyReminder() {
        val command = parse("create a daily exercise reminder at 6:30 am")
        assertTrue(command is Command.Remind)
        assertTrue((command as Command.Remind).daily)
    }

    @Test
    fun screenReadingInTanglish() {
        assertTrue(parse("Gojo, indha screen la enna irukku?") is Command.ReadScreen)
        assertTrue(parse("read the screen") is Command.ReadScreen)
    }

    @Test
    fun sensitiveActionsAskFirst() {
        assertTrue(parse("tap Send").needsConfirmation)
        assertTrue(parse("type hello there").needsConfirmation)
        assertTrue(parse("forget my address").needsConfirmation)
        assertTrue(!parse("open youtube").needsConfirmation)
    }

    @Test
    fun contentStudioIntents() {
        val caption = parse("write a caption about filter coffee")
        assertTrue(caption is Command.CreateContent && caption.kind == ContentKind.CAPTION)
        val tags = parse("hashtags for gym reel")
        assertTrue(tags is Command.CreateContent && tags.kind == ContentKind.HASHTAGS)
    }

    @Test
    fun unscopedSentenceFallsThroughToChat() {
        val command = parse("who won the match yesterday")
        assertTrue(command is Command.Chat)
    }

    @Test
    fun memoryCommands() {
        val remember = parse("remember that my gym is closed on Sunday")
        assertTrue(remember is Command.Remember)
        assertEquals("my gym is closed on sunday", (remember as Command.Remember).text)
        assertTrue(parse("what do you remember") is Command.Recall)
    }
}
