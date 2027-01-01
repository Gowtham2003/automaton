package com.gowthamg.automaton

import com.gowthamg.automaton.engine.failureMessage
import com.gowthamg.automaton.engine.runStates
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.freeTileSlot
import com.gowthamg.automaton.store.AutomationJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TilesTest {

    private val lights = Automation(
        id = "lights", name = "Lights", triggers = listOf(Trigger.Manual), script = "", tileSlot = 2
    )

    private fun state(
        automation: Automation = lights,
        running: List<String> = emptyList(),
        runs: List<RunRecord> = emptyList()
    ) = runStates(listOf(automation), running, runs).single()

    private fun run(success: Boolean, at: Long = 0, id: String = "lights") = RunRecord(
        automationId = id, automationName = "Lights", triggeredAt = at, success = success, output = ""
    )

    @Test
    fun usesTheLatestRunOfThatAutomation() {
        val runs = listOf(run(false, at = 3, id = "other"), run(true, at = 2), run(false, at = 1))
        assertEquals(2L, state(runs = runs).lastRanAt)
        assertFalse(state(runs = runs).lastRunFailed)
        assertEquals(null, state().lastRanAt)
    }

    @Test
    fun showsRunningAndTheLatestResult() {
        assertEquals("Tap to run", state().tileSubtitle)
        assertTrue(state(running = listOf("lights")).isRunning)
        assertEquals("Last run failed", state(runs = listOf(run(false), run(true))).tileSubtitle)
        assertEquals("Tap to run", state(runs = listOf(run(true), run(false))).tileSubtitle)
    }

    @Test
    fun cannotRunWhenOffOrNotSetUp() {
        assertFalse(state(lights.copy(enabled = false)).canRun)
        val setting = Setting.listFromJson(
            org.json.JSONArray("""[{"key":"server","type":"text","label":"Server"}]""")
        )
        assertFalse(state(lights.copy(settings = setting)).canRun)
        assertTrue(state().canRun)
    }

    @Test
    fun failureMessageIsOneLine() {
        assertEquals("Lights failed: No route", failureMessage("Lights", "\nNo route\n  at main.js:1"))
        assertEquals("Lights failed: ", failureMessage("Lights", ""))
    }

    @Test
    fun findsTheFirstFreeTile() {
        assertEquals(1, freeTileSlot(listOf(lights)))
        assertEquals(3, freeTileSlot(listOf(lights, lights.copy(tileSlot = 1))))
        assertEquals(null, freeTileSlot(Tiles.SLOTS.map { lights.copy(tileSlot = it) }))
    }

    @Test
    fun theTileIsSavedButInvalidOnesAreDropped() {
        assertEquals(listOf(lights), AutomationJson.decode(AutomationJson.encode(listOf(lights))))
        val invalid = AutomationJson.encode(listOf(lights.copy(tileSlot = 9)))
        assertEquals(null, AutomationJson.decode(invalid).single().tileSlot)
    }
}
