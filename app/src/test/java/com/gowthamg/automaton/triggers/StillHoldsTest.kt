package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.model.BatteryCondition
import com.gowthamg.automaton.model.Occurrence
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.SunEvent
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.UNREADABLE_SSID
import org.junit.Assert.assertEquals
import org.junit.Test

class StillHoldsTest {

    private val readings = Readings(
        plug = PlugType.USB, battery = 50, screenOn = true, headphones = false, vpn = true, usb = false,
        wifi = "work", rebooted = false, events = listOf(Occurrence(1, 0, 100)), now = 50
    )

    private fun holds(trigger: Trigger, r: Readings = readings, since: Long = 0) = stillHolds(trigger, since, r)

    @Test
    fun `connections are read`() {
        assertEquals(true, holds(Trigger.Charger(true)))
        assertEquals(false, holds(Trigger.Charger(true, PlugType.AC)))
        assertEquals(true, holds(Trigger.Charger(true, PlugType.USB)))
        assertEquals(false, holds(Trigger.Charger(false)))
        assertEquals(false, holds(Trigger.Headphones(true)))
        assertEquals(true, holds(Trigger.Vpn(true)))
        assertEquals(false, holds(Trigger.UsbDevice(true)))
    }

    @Test
    fun `wifi is compared by name when there is one`() {
        assertEquals(true, holds(Trigger.Wifi("work", true)))
        assertEquals(false, holds(Trigger.Wifi("home", true)))
        assertEquals(true, holds(Trigger.Wifi("home", false)))
        assertEquals(true, holds(Trigger.Wifi("", true)))
        assertEquals(false, holds(Trigger.Wifi("", false)))
        val hidden = readings.copy(wifi = UNREADABLE_SSID)
        assertEquals(null, holds(Trigger.Wifi("work", true), hidden))
        assertEquals(true, holds(Trigger.Wifi("", true), hidden))
        assertEquals(false, holds(Trigger.Wifi("work", true), readings.copy(wifi = null)))
    }

    @Test
    fun `screen and battery`() {
        assertEquals(true, holds(Trigger.Screen(ScreenState.UNLOCKED)))
        assertEquals(false, holds(Trigger.Screen(ScreenState.OFF)))
        assertEquals(false, holds(Trigger.BatteryLevel(20, BatteryCondition.BELOW)))
        assertEquals(true, holds(Trigger.BatteryLevel(20, BatteryCondition.ABOVE)))
    }

    @Test
    fun `bluetooth is only known to be gone after a restart`() {
        val trigger = Trigger.Bluetooth("", "", true)
        assertEquals(null, holds(trigger))
        assertEquals(false, holds(trigger, readings.copy(rebooted = true)))
    }

    @Test
    fun `times and the calendar`() {
        val night = Trigger.DailyTime(22, 0, until = 7 * 60)
        val day = 24 * 60 * 60_000L
        assertEquals(true, holds(night, since = day, r = readings.copy(now = day)))
        assertEquals(false, holds(night, since = day, r = readings.copy(now = 3 * day)))
        assertEquals(true, holds(Trigger.CalendarEvent()))
        assertEquals(false, holds(Trigger.CalendarEvent(), readings.copy(now = 100)))
        assertEquals(null, holds(Trigger.CalendarEvent(), readings.copy(events = null)))
    }

    @Test
    fun `what has no end can't be told`() {
        assertEquals(null, holds(Trigger.Sun(SunEvent.SUNSET, 0, null, null)))
        assertEquals(null, holds(Trigger.Manual))
    }
}
