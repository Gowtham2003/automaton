package com.gowthamg.automaton

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.Trigger
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class ShortcutsTest {

    private fun automation(name: String, vararg triggers: Trigger) =
        Automation(id = name, name = name, triggers = triggers.toList(), script = "")

    private fun chosen(vararg automations: Automation) = shortcutAutomations(automations.toList()).map { it.name }

    @Test
    fun offersOnlyThoseStartedByHand() {
        assertEquals(
            listOf("a", "c"),
            chosen(
                automation("a", Trigger.Manual),
                automation("b", Trigger.NetworkChange),
                automation("c", Trigger.DailyTime(8, 0), Trigger.Manual)
            )
        )
    }

    @Test
    fun leavesOutThoseThatCannotRun() {
        val setting = Setting.listFromJson(JSONArray("""[{"key":"server","type":"text","label":"Server"}]"""))
        val manual = automation("a", Trigger.Manual)
        assertEquals(emptyList<String>(), chosen(manual.copy(enabled = false), manual.copy(settings = setting)))
    }

    @Test
    fun keepsTheFirstOnesInOrder() {
        val names = listOf("e", "d", "c", "b", "a")
        assertEquals(listOf("e", "d", "c", "b"), chosen(*names.map { automation(it, Trigger.Manual) }.toTypedArray()))
    }

    @Test
    fun aDisabledShortcutWorksAgainOnceItsRoutineIsBack() {
        // Only the first four are offered again, which would turn theirs back on anyway
        val fifth = listOf("a", "b", "c", "d", "e").map { automation(it, Trigger.Manual) }
        assertEquals(listOf("e"), shortcutsToEnable(listOf("e", "deleted"), fifth))
    }
}
