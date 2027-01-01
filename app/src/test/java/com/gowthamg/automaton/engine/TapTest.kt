package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.Trigger
import org.junit.Assert.assertEquals
import org.junit.Test

class TapTest {

    private val lamp = Automation(id = "a", name = "Lamp", triggers = listOf(Trigger.Manual), script = "")

    @Test
    fun `a routine that is ready runs`() = assertEquals(Tap.Run, tap(lamp))

    @Test
    fun `the user is told why a routine doesn't run`() {
        val unfilled = lamp.copy(
            permissions = Permissions(), settings = listOf(Setting("server", SettingType.TEXT, "Server"))
        )
        assertEquals(Tap.Say("This routine was deleted"), tap(null))
        assertEquals(Tap.Say("Lamp is turned off"), tap(lamp.copy(enabled = false)))
        assertEquals(Tap.Say("Lamp needs setup"), tap(unfilled))
    }

    @Test
    fun `an unfinished trigger doesn't stop a run by hand`() {
        assertEquals(Tap.Run, tap(lamp.copy(triggers = listOf(Trigger.Nfc("", "")))))
    }

    @Test
    fun `a tap while it runs is ignored, unless each tap brings something new`() {
        assertEquals(Tap.Ignore, tap(lamp, isBusy = true))
        assertEquals(Tap.Run, tap(lamp, isBusy = true, waitsItsTurn = true))
    }
}
