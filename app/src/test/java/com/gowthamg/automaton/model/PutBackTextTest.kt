package com.gowthamg.automaton.model

import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PutBackTextTest {

    private fun line(vararg starts: Trigger, pending: Boolean = false) =
        putBackLine(starts.toList(), pending) { hour, minute -> "%02d:%02d".format(hour, minute) }

    @Test
    fun `says what ends it`() {
        assertEquals("Will be put back when you leave Office", line(Trigger.Wifi("Office", true)))
        assertEquals("Will be put back when Wi-Fi disconnects", line(Trigger.Wifi("", true)))
        assertEquals("Will be put back when Car disconnects", line(Trigger.Bluetooth("AA", "Car", true)))
        assertEquals("Will be put back when the charger is disconnected", line(Trigger.Charger(true)))
        assertEquals("Will be put back when the screen turns on", line(Trigger.Screen(ScreenState.OFF)))
        assertEquals(
            "Will be put back when the battery is no longer below 20%",
            line(Trigger.BatteryLevel(20, BatteryCondition.BELOW))
        )
        assertEquals("Will be put back at 07:00", line(Trigger.DailyTime(22, 0, until = 420)))
        assertEquals("Will be put back at sunrise", line(Trigger.Sun(SunEvent.SUNSET, 0, 1.0, 2.0, untilOffset = 0)))
        assertEquals(
            "Will be put back 10 minutes after sunset",
            line(Trigger.Sun(SunEvent.SUNRISE, 0, 1.0, 2.0, untilOffset = 10))
        )
        assertEquals("Will be put back when the event ends", line(Trigger.CalendarEvent()))
    }

    @Test
    fun `several starts end together`() = assertEquals(
        "Will be put back when none of its triggers applies any more",
        line(Trigger.Charger(true), Trigger.Wifi("Office", true))
    )

    @Test
    fun `says when it couldn't`() =
        assertEquals("Couldn't put everything back yet", line(pending = true))

    @Test
    fun `silent offers Do Not Disturb only where Automaton has its own`() {
        val own = silentWarning(35)
        assertTrue(own.offersDnd)
        assertEquals("Putting this back can also turn off a Sleep or Do Not Disturb schedule that started meanwhile.", own.text)
        val shared = silentWarning(34)
        assertFalse(shared.offersDnd)
        assertEquals("${own.text} Vibrate doesn't.", shared.text)
    }


    @Test
    fun `Do Not Disturb is warned about where it isn't Automaton's own`() {
        assertEquals(
            "Putting this back can also turn off a Sleep or Do Not Disturb schedule that is on at that moment. Vibrate doesn't.",
            dndWarning(34)
        )
        assertNull(dndWarning(35))
    }

}
