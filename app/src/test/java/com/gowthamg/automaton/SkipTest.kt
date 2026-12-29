package com.gowthamg.automaton

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkipTest {
    private val now = Situation(minuteOfDay = 600, dayOfWeek = 2, isPluggedIn = false, batteryLevel = 50, wifi = null, isScreenOn = true)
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
            SkipReason.NotMet(anyOf(charging)), SkipReason.StillRunning, SkipReason.NotStarted
        )
        reasons.forEach {
            val skip = Skip(5, "Daily time", it)
            assertEquals(skip, SkipJson.decode(SkipJson.encode(skip)))
        }
    }
}
