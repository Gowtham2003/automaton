package com.gowthamg.automaton.model

import com.gowthamg.automaton.access.neededAccess
import com.gowthamg.automaton.plugin.AutomatonPackage
import com.gowthamg.automaton.plugin.InvalidPackageException
import com.gowthamg.automaton.store.AutomationJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarTriggerTest {
    private val trigger = Trigger.CalendarEvent(false, 10, "Work", "me@example.com", "standup")
    private val automation = Automation(name = "a", triggers = listOf(trigger), script = "")
    private val info = PluginInfo("io.github.example.test", 1)

    private fun export(permissions: Permissions) =
        AutomatonPackage.write(automation, info, permissions).inputStream()

    @Test
    fun savedTriggerIsReadAgain() =
        assertEquals(listOf(automation), AutomationJson.decode(AutomationJson.encode(listOf(automation))))

    @Test
    fun exportLeavesOutCalendarAndWords() {
        val read = AutomatonPackage.read(export(Permissions(granted = setOf(Permission.CALENDAR))))
        assertEquals(listOf(Trigger.CalendarEvent(false, 10)), read.triggers)
    }

    @Test
    fun packageNeedsThePermission() {
        assertThrows(InvalidPackageException::class.java) { AutomatonPackage.read(export(Permissions())) }
    }

    @Test
    fun placeholdersAreOffered() = assertTrue(
        Placeholder.offeredFor(listOf(trigger)).containsAll(listOf(Placeholder.TITLE, Placeholder.LOCATION))
    )

    @Test
    fun needsCalendarAccessThenExactAlarms() {
        assertEquals(Access.CALENDAR, listOf(automation).neededAccess(setOf(Access.CALENDAR, Access.EXACT_ALARMS)))
        assertEquals(Access.EXACT_ALARMS, listOf(automation).neededAccess(setOf(Access.EXACT_ALARMS)))
    }

    private val conditional = Automation(
        name = "c", triggers = listOf(Trigger.Manual), script = "",
        conditions = Condition.Group(conditions = listOf(Condition.Group(any = true, listOf(Condition.CalendarEvent()))))
    )

    @Test fun conditionNeedsAccessButNoAlarms() {
        assertEquals(Access.CALENDAR, listOf(conditional).neededAccess(setOf(Access.CALENDAR, Access.EXACT_ALARMS)))
        assertEquals(null, listOf(conditional).neededAccess(setOf(Access.EXACT_ALARMS)))
    }

    @Test fun packageWithTheConditionNeedsThePermission() {
        assertThrows(InvalidPackageException::class.java) { AutomatonPackage.write(conditional, info, Permissions()) }
    }

    private val meetings = Trigger.CalendarEvent(atStart = true, offset = 10)
    private val minute = 60_000L
    private val first = Occurrence(1, begin = 100 * minute, end = 160 * minute)
    private val second = Occurrence(2, begin = 150 * minute, end = 200 * minute)

    @Test
    fun `a calendar start is on until no matching event is`() {
        assertFalse(meetings.isOn(listOf(first), 89 * minute))
        assertTrue(meetings.isOn(listOf(first), 90 * minute))
        assertTrue(meetings.isOn(listOf(first, second), 170 * minute))
        assertFalse(meetings.isOn(listOf(first, second), 200 * minute))
        // It was deleted
        assertFalse(meetings.isOn(emptyList(), 120 * minute))
    }

    @Test
    fun `the next calendar end is the earliest one ahead`() {
        assertEquals(160 * minute, nextEnd(meetings, listOf(second, first), 100 * minute))
        assertEquals(200 * minute, nextEnd(meetings, listOf(second, first), 160 * minute))
        assertNull(nextEnd(meetings, listOf(first), 160 * minute))
    }

}
