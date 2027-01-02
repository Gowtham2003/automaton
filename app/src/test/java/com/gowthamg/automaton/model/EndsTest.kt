package com.gowthamg.automaton.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class EndsTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val hour = 60 * 60_000L
    private val day = 24 * hour
    private val night = Trigger.DailyTime(22, 0, until = 7 * 60)

    @Test
    fun `a connection ends at the opposite change`() {
        assertTrue(Trigger.Wifi("work", true).isEndedBy(Trigger.Wifi("work", false)))
        assertFalse(Trigger.Wifi("work", true).isEndedBy(Trigger.Wifi("home", false)))
        assertTrue(Trigger.Charger(false).isEndedBy(Trigger.Charger(true)))
        assertFalse(Trigger.Charger(true).isEndedBy(Trigger.Charger(true)))
    }

    @Test
    fun `screen on and unlocked end at screen off, and off ends at on`() {
        assertTrue(Trigger.Screen(ScreenState.UNLOCKED).isEndedBy(Trigger.Screen(ScreenState.OFF)))
        assertTrue(Trigger.Screen(ScreenState.OFF).isEndedBy(Trigger.Screen(ScreenState.ON)))
        assertFalse(Trigger.Screen(ScreenState.ON).isEndedBy(Trigger.Screen(ScreenState.UNLOCKED)))
    }

    @Test
    fun `which triggers can end`() {
        assertTrue(Trigger.DailyTime(22, 0).canEnd && Trigger.DailyTime(22, 0).needsUntil)
        assertTrue(night.hasEnd)
        assertTrue(Trigger.CalendarEvent(atStart = true).hasEnd)
        assertFalse(Trigger.CalendarEvent(atStart = false).canEnd)
        listOf(
            Trigger.Manual, Trigger.Share, Trigger.PhoneStart, Trigger.NetworkChange, Trigger.Interval(60),
            Trigger.Nfc("1", "a"), Trigger.AppNotification("a", "")
        ).forEach { assertFalse(it.typeName, it.canEnd) }
    }

    @Test
    fun `a window over midnight ends the next morning`() {
        assertEquals(day + 7 * hour, endAt(night, 22 * hour, utc))
    }

    @Test
    fun `a sun window without the other event ends after a day`() {
        // North of the Arctic Circle in midsummer
        val sun = Trigger.Sun(SunEvent.SUNSET, 0, 89.0, 0.0, untilOffset = 0)
        val june = 1_813_536_000_000L
        assertEquals(june + day, endAt(sun, june, utc))
    }

    @Test
    fun `the alarm for an end doesn't run the start`() {
        assertNull(startDue(listOf(night), 7 * hour + day, 7 * hour + day, utc))
        assertEquals(night, startDue(listOf(night), 22 * hour, 22 * hour + 4 * 60_000L, utc))
    }

    @Test
    fun `only the triggers that started have an end, each from its own start`() {
        val other = Trigger.DailyTime(9, 0, until = 10 * 60)
        val ends = heldEnds(listOf(night, other), mapOf("night" to 22 * hour), { if (it == night) "night" else "other" }, utc)
        assertEquals(listOf(night to day + 7 * hour), ends)
    }

}
