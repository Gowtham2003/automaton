package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.ShownNotification
import com.gowthamg.automaton.model.Trigger
import org.junit.Assert.assertEquals
import org.junit.Test

class RunsForTest {

    private fun routine(vararg triggers: Trigger, enabled: Boolean = true) =
        Automation(id = "a", name = "Lamp", enabled = enabled, triggers = triggers.toList(), script = "")

    private fun ran(routine: Automation, matches: (Trigger) -> Boolean) =
        listOf(routine).runsFor(matches).map { it.second }

    @Test
    fun `joining a network named beside any network runs once, for the named one`() {
        val home = Trigger.Wifi("Home", true)
        val fired = WifiTracker().apply { update(null) }.update("Home")
        assertEquals(listOf(home), ran(routine(Trigger.Wifi("", true), home)) { it in fired })
    }

    @Test
    fun `so does leaving it`() {
        val home = Trigger.Wifi("Home", false)
        val fired = WifiTracker().apply { update("Home") }.update(null)
        assertEquals(listOf(home), ran(routine(Trigger.Wifi("", false), home)) { it in fired })
    }

    @Test
    fun `switching networks is leaving one and joining another`() {
        val left = Trigger.Wifi("Work", false)
        val joined = Trigger.Wifi("Home", true)
        val fired = WifiTracker().apply { update("Work") }.update("Home")
        assertEquals(listOf(left, joined), ran(routine(left, joined)) { it in fired })
    }

    @Test
    fun `a device named beside any device runs once`() {
        val car = Trigger.Bluetooth("AA", "Car", true)
        val routine = routine(Trigger.Bluetooth("", "", true), car)
        assertEquals(listOf(car), ran(routine) { it is Trigger.Bluetooth && it.isFor("AA", true) })
    }

    @Test
    fun `a notification that two triggers match runs once, for the narrower one`() {
        val narrow = Trigger.AppNotification("chat", "urgent")
        val routine = routine(Trigger.AppNotification("chat", ""), narrow)
        val shown = ShownNotification("chat", "urgent", "now")
        assertEquals(listOf(narrow), ran(routine) { it is Trigger.AppNotification && it.isFor(shown) })
    }

    @Test
    fun `a routine that is off runs for nothing`() {
        val charger = Trigger.Charger(true, PlugType.ANY)
        assertEquals(emptyList<Trigger>(), ran(routine(charger, enabled = false)) { it == charger })
    }
}
