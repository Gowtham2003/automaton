package com.gowthamg.pulse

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
    ) = tileStates(listOf(automation), running, runs).getValue(2)

    private fun run(success: Boolean) = RunRecord(
        automationId = "lights", automationName = "Lights", triggeredAt = 0, success = success, output = ""
    )

    @Test
    fun onlyAutomationsWithATileAreShown() {
        assertEquals(setOf(2), tileStates(listOf(lights, lights.copy(id = "other", tileSlot = null))).keys)
    }

    @Test
    fun showsRunningAndTheLatestResult() {
        assertEquals("Tap to run", state().subtitle)
        assertTrue(state(running = listOf("lights")).isRunning)
        assertEquals("Last run failed", state(runs = listOf(run(false), run(true))).subtitle)
        assertEquals("Tap to run", state(runs = listOf(run(true), run(false))).subtitle)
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
