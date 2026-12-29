package com.gowthamg.automaton

import com.gowthamg.automaton.ui.nextRunText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmallFixesTest {

    private val routine = Automation(name = "Rain", triggers = listOf(Trigger.Manual), script = "")

    private fun run(success: Boolean, output: String) = RunRecord(
        automationId = "rain", automationName = "Rain", triggeredAt = 0, success = success, output = output
    )

    @Test
    fun aFailedRunIsSummedUpByItsFirstError() {
        val output = "Checking\nError: no network\nError: gave up"
        assertEquals("Error: no network", run(false, output).summaryLine)
        assertEquals("Checking", run(true, output).summaryLine)
        assertEquals("Stopped", run(false, "\nStopped\nmore").summaryLine)
    }

    @Test
    fun httpsIsAddedToLinksWithoutAScheme() {
        assertEquals("https://example.com/a.automaton", PluginImport.fullLink(" example.com/a.automaton "))
        assertEquals("https://example.com", PluginImport.fullLink("https://example.com"))
        // Left as it is, to be refused
        assertEquals("http://example.com", PluginImport.fullLink("http://example.com"))
    }

    @Test
    fun widgetButtonsNameTheirRoutine() {
        assertEquals("Run Rain", runButtonDescription("Rain", canRun = true, failed = false))
        assertEquals("Run Rain, last run failed", runButtonDescription("Rain", canRun = true, failed = true))
        assertEquals("Open Automaton for Rain", runButtonDescription("Rain", canRun = false, failed = true))
    }

    @Test
    fun theNextRunOfARoutineWithConditionsIsOnlyACheck() {
        assertEquals("Rain runs tomorrow at 7:00", nextRunText(routine, isToday = false, "7:00"))
        val conditional = routine.copy(conditions = Condition.Group(conditions = listOf(Condition.Wifi("Home", connected = true))))
        assertEquals("Rain: next check at 7:00", nextRunText(conditional, isToday = true, "7:00"))
    }

    @Test
    fun aDuplicateIsNotTheExportedPlugin() {
        val exported = routine.copy(exportedAs = PluginInfo("id", 1), tileSlot = 1)
        val copy = exported.duplicated()
        assertNotEquals(exported.id, copy.id)
        assertEquals("Rain (copy)", copy.name)
        assertNull(copy.exportedAs)
        assertNull(copy.tileSlot)
    }
}
