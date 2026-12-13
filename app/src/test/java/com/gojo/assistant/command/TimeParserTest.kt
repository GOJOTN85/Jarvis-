package com.gojo.assistant.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class TimeParserTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val now: Long = Instant.parse("2026-12-13T04:30:00Z").toEpochMilli() // 10:00 IST, Saturday

    private fun at(text: String): Long? = TimeParser.parse(text, now, zone)?.at

    @Test
    fun twelveHourWithSuffix() {
        val result = at("remind me at 7pm")
        assertNotNull(result)
        val zoned = Instant.ofEpochMilli(result!!).atZone(zone)
        assertEquals(19, zoned.hour)
        assertEquals(0, zoned.minute)
    }

    @Test
    fun minutesAndSuffix() {
        val result = at("call at 9:30 pm")
        assertNotNull(result)
        val zoned = Instant.ofEpochMilli(result!!).atZone(zone)
        assertEquals(21, zoned.hour)
        assertEquals(30, zoned.minute)
    }

    @Test
    fun relativeMinutes() {
        assertEquals(now + 10 * 60_000L, at("in 10 minutes"))
    }

    @Test
    fun relativeHours() {
        assertEquals(now + 2 * 3_600_000L, at("in 2 hours"))
    }

    @Test
    fun pastTimeRollsToTomorrow() {
        val result = at("at 7")
        assertNotNull(result)
        assertTrue("7 am tomorrow should be in the future", result!! > now)
        assertEquals(7, Instant.ofEpochMilli(result).atZone(zone).hour)
    }

    @Test
    fun tomorrowKeepsHour() {
        val result = at("tomorrow at 8 am")
        assertNotNull(result)
        val zoned = Instant.ofEpochMilli(result!!).atZone(zone)
        assertEquals(8, zoned.hour)
        assertEquals(14, zoned.dayOfMonth)
    }

    @Test
    fun tamilNightWording() {
        val result = at("night 8 ku remind pannu")
        assertNotNull(result)
        val zoned = Instant.ofEpochMilli(result!!).atZone(zone)
        assertEquals(20, zoned.hour)
    }

    @Test
    fun dailyKeyword() {
        assertTrue(TimeParser.isDaily("daily exercise reminder at 6:30 am"))
        assertEquals(false, TimeParser.isDaily("remind me at 6"))
    }

    @Test
    fun noTimeMeansNull() {
        assertNull(at("remind me to drink water"))
    }

    @Test
    fun formattingIsReadable() {
        val today = TimeParser.format(now)
        assertTrue(today.contains("today") || today.contains("tomorrow"))
    }
}
