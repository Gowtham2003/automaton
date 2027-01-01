package com.gowthamg.automaton.ui.routines

import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttentionTest {

    private val car = Automation(name = "Car", triggers = listOf(Trigger.Bluetooth("", "", true)), script = "")
    private val unfilled = car.copy(
        id = "plugin", enabled = false, settings = listOf(Setting("url", SettingType.URL, "Address"))
    )

    private fun run(automation: Automation, success: Boolean, at: Long = 0) = RunRecord(
        automationId = automation.id, automationName = automation.name, triggeredAt = at, success = success, output = ""
    )

    @Test
    fun setupCountsEvenWhileOff() {
        assertEquals(Attention.NeedsSetup(listOf("Address")), unfilled.attention(null, emptySet()))
    }

    @Test
    fun accessComesBeforeAFailedRun() {
        val failed = run(car, success = false)
        assertEquals(Attention.NeedsAccess(Access.BLUETOOTH), car.attention(failed, setOf(Access.BLUETOOTH)))
        assertEquals(Attention.Failed(failed), car.attention(failed, setOf(Access.BACKGROUND)))
    }

    @Test
    fun nothingWhileOffOrWorking() {
        assertNull(car.copy(enabled = false).attention(run(car, success = false), setOf(Access.BLUETOOTH)))
        assertNull(car.attention(run(car, success = true), setOf(Access.BACKGROUND)))
        assertNull(car.attention(null, emptySet()))
    }

    @Test
    fun onlyTheLatestRunCountsAndEachRoutineAppearsOnce() {
        val fine = car.copy(id = "fine")
        val broken = car.copy(id = "broken")
        val runs = listOf(
            run(fine, success = true, at = 2), run(broken, success = false, at = 2), run(fine, success = false, at = 1)
        )

        val list = homeList(listOf(fine, broken, unfilled), runs, emptySet(), nowMs = 0)

        assertEquals(listOf(broken, unfilled), list.routines(HomeGroup.NEEDS_ATTENTION))
        assertEquals(listOf(fine), list.routines(HomeGroup.WHEN_SOMETHING_HAPPENS))
        assertEquals(2, list.size)
    }

    @Test
    fun routinesAreGroupedByWhenTheyRun() {
        fun routine(id: String, vararg triggers: Trigger) = car.copy(id = id, triggers = triggers.toList())
        val hourly = routine("hourly", Trigger.Interval(60))
        val quarterly = routine("quarterly", Trigger.Manual, Trigger.Interval(15))
        val torch = routine("torch", Trigger.Manual)
        val link = routine("link", Trigger.Share)
        val off = routine("off", Trigger.Manual).copy(enabled = false)

        val list = homeList(listOf(off, torch, car, hourly, link, quarterly), emptyList(), emptySet(), nowMs = 60_000)

        assertEquals(
            listOf(HomeGroup.ON_A_SCHEDULE, HomeGroup.WHEN_SOMETHING_HAPPENS, HomeGroup.WHEN_YOU_START_IT, HomeGroup.TURNED_OFF),
            list.keys.toList()
        )
        // Soonest first
        assertEquals(listOf(quarterly, hourly), list.routines(HomeGroup.ON_A_SCHEDULE))
        assertEquals(listOf(car), list.routines(HomeGroup.WHEN_SOMETHING_HAPPENS))
        assertEquals(listOf(torch, link), list.routines(HomeGroup.WHEN_YOU_START_IT))
        assertEquals(listOf(off), list.routines(HomeGroup.TURNED_OFF))
    }

    private fun Map<HomeGroup, List<Pair<Automation, Attention?>>>.routines(group: HomeGroup) =
        this[group].orEmpty().map { it.first }
}
