package com.gowthamg.automaton.model

import com.gowthamg.automaton.access.neededAccess
import com.gowthamg.automaton.plugin.AutomatonPackage
import com.gowthamg.automaton.store.AutomationJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ConditionsTest {

    private val now = Situation(
        minuteOfDay = 10 * 60, dayOfWeek = Calendar.MONDAY, isPluggedIn = true, batteryLevel = 50, wifi = "Office",
        isScreenOn = true, isOnline = true
    )
    private val yes = Condition.Charger(true)
    private val no = Condition.Charger(false)

    private fun all(vararg conditions: Condition) = Condition.Group(any = false, conditions.toList())
    private fun any(vararg conditions: Condition) = Condition.Group(any = true, conditions.toList())

    @Test
    fun timeRangeIncludesItsStartButNotItsEnd() {
        val range = Condition.TimeRange(9 * 60, 18 * 60)
        fun metAt(minute: Int) = range.isMet(now.copy(minuteOfDay = minute))
        assertFalse(metAt(9 * 60 - 1))
        assertTrue(metAt(9 * 60))
        assertTrue(metAt(18 * 60 - 1))
        assertFalse(metAt(18 * 60))
    }

    @Test
    fun timeRangeCanPassMidnight() {
        val night = Condition.TimeRange(22 * 60, 6 * 60)
        fun metAt(minute: Int) = night.isMet(now.copy(minuteOfDay = minute))
        assertTrue(metAt(23 * 60))
        assertTrue(metAt(0))
        assertFalse(metAt(6 * 60))
        assertFalse(metAt(12 * 60))
        assertTrue("the same time twice is all day", Condition.TimeRange(60, 60).isMet(now))
    }

    @Test
    fun daysBatteryAndCharger() {
        assertTrue(Condition.Days(setOf(Calendar.MONDAY, Calendar.FRIDAY)).isMet(now))
        assertFalse(Condition.Days(setOf(Calendar.SUNDAY)).isMet(now))
        assertTrue(Condition.Battery(40, BatteryCondition.ABOVE).isMet(now))
        assertFalse(Condition.Battery(50, BatteryCondition.BELOW).isMet(now))
        assertTrue(yes.isMet(now))
        assertFalse(no.isMet(now))
    }

    @Test
    fun screenOnAndOff() {
        assertTrue(Condition.Screen(on = true).isMet(now))
        assertFalse(Condition.Screen(on = false).isMet(now))
        assertTrue(Condition.Screen(on = false).isMet(now.copy(isScreenOn = false)))
        assertFalse(Condition.Screen(on = true).isMet(now.copy(isScreenOn = false)))
    }

    @Test
    fun screenConditionsSurviveARoundTrip() {
        val group = all(Condition.Screen(true), Condition.Screen(false))
        assertEquals(group, ConditionJson.decode(ConditionJson.encode(group)))
    }

    @Test
    fun wifiNames() {
        assertTrue(Condition.Wifi("Office", connected = true).isMet(now))
        assertFalse(Condition.Wifi("Home", connected = true).isMet(now))
        assertTrue(Condition.Wifi("Home", connected = false).isMet(now))
        assertTrue(Condition.Wifi("Home", connected = false).isMet(now.copy(wifi = null)))
        assertTrue(Condition.Wifi("", connected = true).isMet(now))
        assertTrue(Condition.Wifi("", connected = false).isMet(now.copy(wifi = null)))
    }

    @Test
    fun aNetworkWhoseNameCannotBeReadIsNeitherOneNorTheOther() {
        val unreadable = now.copy(wifi = UNREADABLE_SSID)
        assertFalse(Condition.Wifi("Home", connected = true).isMet(unreadable))
        assertFalse(Condition.Wifi("Home", connected = false).isMet(unreadable))
        assertTrue(Condition.Wifi("", connected = true).isMet(unreadable))
    }

    @Test
    fun groupsCombineWithAndAndOr() {
        assertTrue(NO_CONDITIONS.isMet(now))
        assertTrue(all(yes, yes).isMet(now))
        assertFalse(all(yes, no).isMet(now))
        assertTrue(any(no, yes).isMet(now))
        assertFalse(any(no, no).isMet(now))
        // yes AND (no OR yes), then no OR (yes AND no)
        assertTrue(all(yes, any(no, yes)).isMet(now))
        assertFalse(any(no, all(yes, no)).isMet(now))
    }

    @Test
    fun internetIsMetByTheConnection() {
        assertTrue(Condition.Internet(true).isMet(now))
        assertFalse(Condition.Internet(false).isMet(now))
        assertTrue(Condition.Internet(false).isMet(now.copy(isOnline = false)))
    }

    @Test
    fun situationFollowsTheTimeZone() {
        // Thursday 1 January 1970, 00:00 UTC
        val utc = Situation.at(0, false, 50, null, isScreenOn = true, isOnline = true, zone = TimeZone.getTimeZone("UTC"))
        assertEquals(0 to Calendar.THURSDAY, utc.minuteOfDay to utc.dayOfWeek)
        val newYork = Situation.at(0, false, 50, null, isScreenOn = true, isOnline = true, zone = TimeZone.getTimeZone("GMT-5"))
        assertEquals(19 * 60 to Calendar.WEDNESDAY, newYork.minuteOfDay to newYork.dayOfWeek)
    }

    private val everything = all(
        Condition.TimeRange(9 * 60 + 5, 0),
        Condition.Days(setOf(Calendar.SUNDAY, Calendar.SATURDAY)),
        Condition.Internet(false),
        any(Condition.Battery(20, BatteryCondition.BELOW), all(yes, Condition.Wifi("Office", false)))
    )

    @Test
    fun savedConditionsAreReadAgain() {
        assertEquals(everything, ConditionJson.decode(ConditionJson.encode(everything)))
        val automation = Automation(name = "a", triggers = listOf(Trigger.Manual), script = "", conditions = everything)
        assertEquals(listOf(automation), AutomationJson.decode(AutomationJson.encode(listOf(automation))))
    }

    @Test
    fun anAutomationSavedBeforeConditionsExistedHasNone() {
        val old = """[{"id":"a","name":"a","triggers":[{"type":"Manual"}],"script":""}]"""
        assertEquals(NO_CONDITIONS, AutomationJson.decode(old).single().conditions)
    }

    @Test
    fun anAutomationWithUnreadableConditionsIsDropped() {
        val saved = """[{"id":"a","name":"a","triggers":[{"type":"Manual"}],"script":"","conditions":{"all":[{"type":"moon"}]}}]"""
        assertTrue(AutomationJson.decode(saved).isEmpty())
    }

    @Test
    fun badConditionsAreErrors() {
        listOf(
            """{}""", """{"all":[],"any":[]}""", """{"all":[{"type":"moon"}]}""",
            """{"all":[{"type":"time","from":"9:00","to":"18:00"}]}""",
            """{"all":[{"type":"time","from":"09:00","to":"24:00"}]}""",
            """{"all":[{"type":"days","days":[]}]}""", """{"all":[{"type":"days","days":["monday"]}]}""",
            """{"all":[{"type":"battery","condition":"above","threshold":100}]}""",
            """{"all":[{"type":"charger"}]}""", """{"all":[{"any":[{"all":[{"any":[]}]}]}]}"""
        ).forEach { json ->
            assertThrows(json, Exception::class.java) { ConditionJson.decode(JSONObject(json)) }
        }
    }

    @Test
    fun cleaningRemovesEmptyGroupsAndSpaces() {
        val messy = all(any(), Condition.Wifi(" Office ", true), any(all()))
        assertEquals(all(Condition.Wifi("Office", true)), messy.cleaned())
    }

    @Test
    fun exportKeepsConditionsButNotNetworkNames() {
        val automation = Automation(name = "a", triggers = listOf(Trigger.Manual), script = "", conditions = everything)
        val info = PluginInfo("io.github.example.test", 1)
        val read = AutomatonPackage.read(AutomatonPackage.write(automation, info, Permissions()).inputStream())
        assertEquals(everything.withoutNames(), read.conditions)
        assertFalse(read.conditions.flatten().any { it is Condition.Wifi && it.ssid.isNotEmpty() })
        assertEquals(read.conditions, read.toAutomation().conditions)
    }

    @Test
    fun aNamedNetworkInAConditionNeedsLocation() {
        fun automation(ssid: String) = Automation(
            name = "a", triggers = listOf(Trigger.Manual), script = "", conditions = all(any(Condition.Wifi(ssid, true)))
        )
        val missing = setOf(Access.WIFI_NAMES)
        assertEquals(Access.WIFI_NAMES, listOf(automation("Office")).neededAccess(missing))
        assertEquals(null, listOf(automation("")).neededAccess(missing))
    }

    @Test
    fun calendarEvent() {
        val event = Occurrence(1, begin = 100, end = 200, title = "Standup")
        fun met(c: Condition.CalendarEvent, at: Long, events: List<Occurrence>? = listOf(event)) =
            c.isMet(now.copy(nowMs = at, events = events))
        val during = Condition.CalendarEvent()
        val notDuring = Condition.CalendarEvent(during = false)
        assertTrue(met(during, 100))
        assertFalse(met(during, 200))
        assertTrue(met(notDuring, 200))
        assertFalse(met(during, 150, null))
        assertFalse(met(notDuring, 150, null))
        assertFalse(met(Condition.CalendarEvent(words = "gym"), 150))
    }

    @Test
    fun calendarEventIsSavedAndExportedWithoutNames() {
        val group = Condition.Group(conditions = listOf(Condition.CalendarEvent(false, "Work", "me@example.com", "leave", true)))
        assertEquals(group, ConditionJson.decode(ConditionJson.encode(group)))
        assertEquals(listOf(Condition.CalendarEvent(during = false, allDay = true)), group.withoutNames().conditions)
    }
}
