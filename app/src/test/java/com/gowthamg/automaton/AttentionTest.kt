package com.gowthamg.automaton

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

        val list = homeList(listOf(fine, broken, unfilled), runs, emptySet())

        assertEquals(listOf(broken, unfilled), list.needAttention.map { it.first })
        assertEquals(listOf(fine), list.others)
    }
}
