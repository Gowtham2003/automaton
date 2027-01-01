package com.gowthamg.automaton.model

import com.gowthamg.automaton.access.ownNeededAccess
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkipTest {
    private val now = Situation(minuteOfDay = 600, dayOfWeek = 2, isPluggedIn = false, batteryLevel = 50, wifi = null, isScreenOn = true, isOnline = true)
    private val charging = Condition.Charger(connected = true)
    private val unplugged = Condition.Charger(connected = false)
    private val onWifi = Condition.Wifi("", connected = true)

    private fun all(vararg conditions: Condition) = Condition.Group(conditions = conditions.toList())
    private fun anyOf(vararg conditions: Condition) = Condition.Group(any = true, conditions = conditions.toList())

    @Test fun nothingIsUnmetWhenMet() {
        assertNull(NO_CONDITIONS.unmet(now))
        assertNull(all(unplugged, anyOf(charging, unplugged)).unmet(now))
    }

    @Test fun theFirstFailingConditionOfAllIsNamed() {
        assertEquals(charging, all(unplugged, charging, onWifi).unmet(now))
        assertEquals(onWifi, all(unplugged, all(onWifi)).unmet(now))
    }

    @Test fun anAnyGroupIsNamedAsAWhole() {
        val either = anyOf(charging, onWifi)
        assertEquals(either, all(unplugged, either).unmet(now))
    }

    @Test fun skipsSurviveSaving() {
        val reasons = listOf(
            SkipReason.NotMet(charging), SkipReason.NotMet(anyOf(charging, onWifi)),
            SkipReason.NotMet(anyOf(charging)), SkipReason.StillRunning, SkipReason.QueueFull,
            SkipReason.NotStarted
        )
        reasons.forEach {
            val skip = Skip(5, "Daily time", it)
            assertEquals(skip, SkipJson.decode(SkipJson.encode(skip)))
        }
    }

    @Test fun aDamagedSkipIsNotRead() {
        listOf(
            "{}", """{"reason":"running"}""", """{"at":"then","event":"e","reason":"running"}""",
            """{"at":1,"reason":"running"}""", """{"at":1,"event":"e"}""",
            """{"at":1,"event":"e","condition":{"type":"FromTheFuture"}}"""
        ).forEach { assertNull(it, SkipJson.decode(JSONObject(it))) }
    }

    @Test fun aSkipIsShownOnlyWhileNewerThanTheLatestRun() {
        val skip = Skip(100, "Daily time", SkipReason.StillRunning)
        fun run(at: Long) = RunRecord(automationId = "a", automationName = "a", triggeredAt = at, success = true, output = "")
        assertEquals(skip, skipToShow(skip, null))
        assertEquals(skip, skipToShow(skip, run(50)))
        assertNull(skipToShow(skip, run(150)))
    }

    @Test fun aRoutineLacksAccessOnlyForWhatItNeedsItself() {
        val routine = Automation(name = "a", triggers = listOf(Trigger.Bluetooth("", "", true)), script = "")
        assertEquals(null, routine.ownNeededAccess(setOf(Access.BACKGROUND)))
        assertEquals(Access.BLUETOOTH, routine.ownNeededAccess(setOf(Access.BACKGROUND, Access.BLUETOOTH)))
    }
}
