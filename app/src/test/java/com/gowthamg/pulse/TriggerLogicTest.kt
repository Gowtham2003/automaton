package com.gowthamg.pulse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class TriggerLogicTest {

    private fun next(hour: Int, minute: Int, now: String, zone: String = "Asia/Kolkata"): String {
        val zoneId = ZoneId.of(zone)
        val nowMs = LocalDateTime.parse(now).atZone(zoneId).toInstant().toEpochMilli()
        val nextMs = nextDailyOccurrence(hour, minute, nowMs, TimeZone.getTimeZone(zone))
        return java.time.Instant.ofEpochMilli(nextMs).atZone(zoneId).toLocalDateTime().toString()
    }

    @Test
    fun `daily time later today`() =
        assertEquals("2026-12-25T18:30", next(18, 30, "2026-12-25T10:00:00"))

    @Test
    fun `daily time already passed moves to tomorrow, across the year end`() =
        assertEquals("2027-01-01T08:00", next(8, 0, "2026-12-31T10:00:00"))

    @Test
    fun `an alarm firing exactly on time schedules tomorrow, not itself`() =
        assertEquals("2026-12-26T08:00", next(8, 0, "2026-12-25T08:00:00"))

    @Test
    fun `daily time keeps its wall clock time across daylight saving changes`() {
        assertEquals("2026-03-08T08:00", next(8, 0, "2026-03-07T09:00:00", "America/New_York"))
        assertEquals("2026-11-01T08:00", next(8, 0, "2026-10-31T09:00:00", "America/New_York"))
    }

    @Test
    fun `several daily triggers share one alarm, and the one that came due is identified`() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(time: String) = java.time.Instant.parse("2026-12-25T${time}Z").toEpochMilli()
        val morning = Trigger.DailyTime(8, 0)
        val evening = Trigger.DailyTime(20, 0)
        val triggers = listOf(evening, Trigger.NetworkChange, morning)

        assertEquals(at("08:00:00"), nextDailyAlarm(triggers, at("07:00:00"), utc))
        assertEquals(morning, dueDailyTrigger(triggers, at("08:00:00"), utc))
        assertEquals(at("20:00:00"), nextDailyAlarm(triggers, at("08:00:00"), utc))
        assertEquals("a late alarm", evening, dueDailyTrigger(triggers, at("20:40:00"), utc))
        assertEquals(null, nextDailyAlarm(listOf(Trigger.NetworkChange), at("08:00:00"), utc))
    }

    @Test
    fun `battery thresholds are exclusive`() {
        val below = Trigger.BatteryLevel(20, BatteryCondition.BELOW)
        assertTrue(below.isMet(19))
        assertFalse(below.isMet(20))
        val above = Trigger.BatteryLevel(80, BatteryCondition.ABOVE)
        assertTrue(above.isMet(81))
        assertFalse(above.isMet(80))
    }

    @Test
    fun `edge fires once per transition and again after resetting`() {
        val edges = EdgeDetector()
        assertEquals(
            listOf(false, true, false, false, true),
            listOf(false, true, true, false, true).map { edges.update("a", it) }
        )
    }

    @Test
    fun `primed edge does not fire until the condition clears`() {
        val edges = EdgeDetector()
        edges.prime("a", true)
        assertFalse(edges.update("a", true))
        assertTrue("other automations are independent", edges.update("b", true))
        edges.update("a", false)
        assertTrue(edges.update("a", true))
    }

    @Test
    fun `change detector ignores repeats and the initial value`() {
        val changes = ChangeDetector("wifi")
        assertEquals(
            listOf(false, true, false, true),
            listOf("wifi", "cellular", "cellular", "wifi").map { changes.update(it) }
        )
    }
}
