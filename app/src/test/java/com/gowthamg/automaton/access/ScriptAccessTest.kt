package com.gowthamg.automaton.access

import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.SoundMode
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.toScript
import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptAccessTest {

    private fun needs(vararg actions: Action) = scriptAccess(actions.toList().toScript())

    @Test
    fun `actions need the access their script does`() {
        assertEquals(listOf(Access.DO_NOT_DISTURB), needs(Action.SetSound(SoundMode.SILENT)))
        assertEquals(listOf(Access.DO_NOT_DISTURB), needs(Action.DoNotDisturb(true)))
        assertEquals(listOf(Access.SYSTEM_SETTINGS), needs(Action.SetBrightness(null)))
        assertEquals(listOf(Access.SYSTEM_SETTINGS), needs(Action.SetScreenTimeout(30)))
        assertEquals(listOf(Access.DISPLAY_OVER_APPS), needs(Action.OpenApp("com.example")))
        assertEquals(listOf(Access.DISPLAY_OVER_APPS), needs(Action.OpenLink("https://example.com")))
        assertEquals(emptyList<Access>(), needs(Action.Vibrate))
    }

    @Test
    fun `code of the user's own needs whatever it calls`() {
        val code = Action.RunCode("await atm.calendar.add({}); atm.sound.setDoNotDisturb(true)", "")
        assertEquals(listOf(Access.CALENDAR_EDIT, Access.DO_NOT_DISTURB), needs(code))
    }

    @Test
    fun `a script without the permission needs nothing for what it can't call`() {
        assertEquals(emptyList<Access>(), scriptAccess("atm.sound.setDoNotDisturb(true)", Permissions()))
    }

    @Test
    fun `every kind of access can be asked for`() {
        assertEquals(Access.entries.toSet(), ACCESS_ORDER.toSet())
        assertEquals(Access.entries.size, ACCESS_ORDER.size)
    }
}
