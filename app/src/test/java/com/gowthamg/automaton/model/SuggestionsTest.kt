package com.gowthamg.automaton.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SuggestionsTest {

    private val silence = Action.SetSound(SoundMode.SILENT)
    private val soundOn = Action.SetSound(SoundMode.NORMAL)

    private fun automation(trigger: Trigger, vararg actions: Action) = Automation(
        name = "a", triggers = listOf(trigger), script = actions.toList().toScript(), actions = actions.toList()
    )

    @Test
    fun `what stays changed is undone by the opposite trigger`() {
        val undo = automation(
            Trigger.Charger(true), Action.Notify("Hi", ""), silence, Action.Torch(true), Action.SetVolume(VolumeType.MEDIA, 0)
        ).undoing(emptyList())!!
        assertEquals(listOf(Trigger.Charger(false)), undo.triggers)
        assertEquals(listOf(soundOn, Action.Torch(false)), undo.actions)
        assertEquals("atm.sound.setMode('normal');\natm.device.setTorch(false);", undo.script)
    }

    @Test
    fun `an event's start is undone when it ends, without the early start`() {
        val meeting = Trigger.CalendarEvent(true, 10, "Work", "me@example.com", "standup")
        assertEquals(
            Trigger.CalendarEvent(false, 0, "Work", "me@example.com", "standup"),
            automation(meeting, Action.DoNotDisturb(true)).undoing(emptyList())!!.triggers[0]
        )
    }

    @Test
    fun `the chosen network or device is kept`() {
        assertEquals(
            Trigger.Wifi("Office", false), automation(Trigger.Wifi("Office", true), silence).undoing(emptyList())!!.triggers[0]
        )
        assertEquals(
            Trigger.Bluetooth("AA", "Car", true),
            automation(Trigger.Bluetooth("AA", "Car", false), silence).undoing(emptyList())!!.triggers[0]
        )
    }

    @Test
    fun `a time of day ends the next morning`() = assertEquals(
        Trigger.DailyTime(7, 30, exact = true),
        automation(Trigger.DailyTime(22, 30, exact = true), Action.DoNotDisturb(true)).undoing(emptyList())!!.triggers[0]
    )

    @Test
    fun `nothing is offered without something to undo or a moment for it`() {
        assertNull(automation(Trigger.Charger(true), Action.Vibrate, soundOn).undoing(emptyList()))
        assertNull(automation(Trigger.Charger(true), Action.Torch(true), Action.Wait(5), Action.Torch(false)).undoing(emptyList()))
        assertNull(automation(Trigger.Manual, silence).undoing(emptyList()))
        val two = automation(Trigger.Charger(true), silence).copy(triggers = listOf(Trigger.Charger(true), Trigger.Headphones(true)))
        assertNull(two.undoing(emptyList()))
        assertNull(automation(Trigger.Charger(true), silence).copy(actions = null).undoing(emptyList()))
    }

    @Test
    fun `nothing is offered if another automation already does it`() {
        val night = automation(Trigger.DailyTime(22, 0), silence)
        val morning = automation(Trigger.DailyTime(6, 0), soundOn)
        assertNull(night.undoing(listOf(night, morning)))
        assertEquals(listOf(soundOn), night.undoing(listOf(night, morning.copy(actions = listOf(Action.Vibrate))))!!.actions)
    }

    @Test
    fun `ideas have nothing wrong but an app to choose`() = IDEAS.forEach { idea ->
        assertNull(idea.name, idea.actions.problem())
        idea.actions.filter { it != Action.OpenApp("") }.forEach { assertNull(idea.name, it.problem()) }
        assertEquals(idea.conditions, idea.conditions.cleaned())
    }

    @Test
    fun `starter ideas can be saved as they are`() {
        assertEquals(
            listOf("Silence at night", "Unplug reminder", "Torch for a minute", "Read shared text aloud"),
            STARTER_IDEAS.map { it.name }
        )
        STARTER_IDEAS.forEach { assertNull(it.name, it.actions.problem()) }
        STARTER_IDEAS.forEach { assertNotNull(it.name, it.summary) }
        // Four tiles in four colours
        assertEquals(4, STARTER_IDEAS.map { it.trigger::class }.distinct().size)
    }
}
