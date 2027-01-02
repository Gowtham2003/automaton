package com.gowthamg.automaton.model

import com.gowthamg.automaton.ui.activity.startedBy
import org.junit.Assert.assertEquals
import org.junit.Test

class EventKindTest {

    private fun words(trigger: Trigger) = startedBy(trigger.displayName)

    @Test
    fun `a run at sunrise or sunset says so, not that a time of day started it`() {
        assertEquals("Sunset", words(Trigger.Sun(SunEvent.SUNSET, 0, 1.0, 1.0)))
        assertEquals("30 minutes before sunrise", words(Trigger.Sun(SunEvent.SUNRISE, -30, 1.0, 1.0)))
    }

    @Test
    fun `every kind of trigger has the kind of its event`() {
        val expected = mapOf(
            Trigger.Manual to EventKind.USER,
            Trigger.Share to EventKind.SHARE,
            Trigger.PhoneStart to EventKind.PHONE_START,
            Trigger.Nfc("", "") to EventKind.NFC,
            Trigger.AppNotification("", "") to EventKind.NOTIFICATION,
            Trigger.CalendarEvent() to EventKind.CALENDAR,
            Trigger.TextMessage() to EventKind.TEXT_MESSAGE,
            Trigger.DailyTime(7, 5) to EventKind.DAILY
        )
        expected.forEach { (trigger, kind) -> assertEquals(trigger.displayName, kind, eventKind(trigger.displayName)) }
        INTERVALS.forEach { assertEquals(EventKind.REPEAT, eventKind(Trigger.Interval(it).displayName)) }
        assertEquals(EventKind.ROUTINE, eventKind(EVENT_ROUTINE))
        TRIGGER_TYPES
            .filter { type -> type !is Trigger.Interval && expected.keys.none { it.javaClass == type.javaClass } }
            .forEach { assertEquals(it.displayName, EventKind.OTHER, eventKind(it.displayName)) }
    }
}
