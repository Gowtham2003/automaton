package com.gowthamg.automaton.store

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.SunEvent
import com.gowthamg.automaton.model.TRIGGER_TYPES
import com.gowthamg.automaton.model.Trigger
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomationJsonTest {

    @Test
    fun `every trigger type survives a round trip`() {
        val automations = listOf(
            Automation(name = "all", triggers = TRIGGER_TYPES, script = "toast(\"hi\\n\")"),
            Automation(name = "off", triggers = TRIGGER_TYPES.take(1), script = "", enabled = false),
            Automation(
                name = "imported", triggers = TRIGGER_TYPES, script = "",
                permissions = Permissions(setOf("example.com", "*.example.org"), granted = setOf(Permission.NOTIFY))
            ),
            Automation(name = "none", triggers = TRIGGER_TYPES, script = "", permissions = Permissions()),
            Automation(
                name = "opens", triggers = TRIGGER_TYPES, script = "",
                permissions = Permissions(granted = setOf(Permission.OPEN)), opensWithoutTap = true
            )
        )
        assertEquals(automations, AutomationJson.decode(AutomationJson.encode(automations)))
    }

    @Test
    fun `the switch and the ends survive a round trip`() {
        val automation = Automation(
            name = "x", script = "", putBack = true,
            triggers = listOf(
                Trigger.DailyTime(22, 0, until = 420),
                Trigger.Sun(SunEvent.SUNSET, 0, 12.0, 77.0, untilOffset = 30)
            )
        )
        val read = AutomationJson.decode(AutomationJson.encode(listOf(automation))).single()
        assertEquals(automation.triggers, read.triggers)
        assertTrue(read.putBack)
    }

    @Test
    fun `every screen state survives a round trip`() {
        val saved = listOf(Automation(name = "screen", triggers = ScreenState.entries.map { Trigger.Screen(it) }, script = ""))
        assertEquals(saved, AutomationJson.decode(AutomationJson.encode(saved)))
    }

    @Test
    fun `automations saved with a single trigger still load`() {
        val json = """[{"id":"x","name":"old","script":"s","enabled":false,"trigger":{"type":"DailyTime","hour":7,"minute":30}}]"""
        assertEquals(
            listOf(Automation("x", "old", listOf(Trigger.DailyTime(7, 30)), "s", enabled = false)),
            AutomationJson.decode(json)
        )
    }

    @Test
    fun `unreadable entries are skipped without losing the rest`() {
        val good = Automation(id = "ok", name = "ok", triggers = listOf(Trigger.DailyTime(8, 5)), script = "")
        val goodJson = AutomationJson.encode(listOf(good)).removeSurrounding("[", "]")
        val json = """[{"id":"x","name":"x","script":"","trigger":{"type":"FromTheFuture"}}, {"id":"y"}, 3, $goodJson]"""
        assertEquals(listOf(good), AutomationJson.decode(json))
    }

    @Test
    fun `unreadable permissions never leave an automation unrestricted`() {
        listOf("null", "true", "{\"future\":true}").forEach { permissions ->
            val json = """[{"id":"x","name":"x","script":"","triggers":[],"permissions":$permissions}]"""
            assertEquals(emptyList<Automation>(), AutomationJson.decode(json))
        }
    }

    @Test
    fun `corrupt json decodes to nothing`() =
        assertEquals(emptyList<Automation>(), AutomationJson.decode("{not json"))

    private val readable = Automation(id = "ok", name = "ok", triggers = listOf(Trigger.DailyTime(8, 5)), script = "")

    @Test
    fun `unreadable entries stay through later saves and still don't load`() {
        val stored = """[{"id":"t","name":"t","script":"","triggers":[{"type":"FromTheFuture","x":1}]},
            {"id":"p","name":"p","script":"","triggers":[],"permissions":{"future":true}},
            {"id":"c","name":"c","script":"","triggers":[],"conditions":{"type":"FromTheFuture"}}, 3]"""
        val once = AutomationJson.encode(listOf(readable), stored)
        val twice = AutomationJson.encode(listOf(readable), once)

        assertEquals(once, twice)
        assertEquals(listOf(readable), AutomationJson.decode(twice))
        assertEquals(listOf("ok", "t", "p", "c"), AutomationJson.ids(twice))
        val kept = JSONArray(twice)
        val original = JSONArray(stored)
        assertEquals(original.length() + 1, kept.length())
        for (i in 0 until original.length()) assertEquals(original.get(i).toString(), kept.get(i + 1).toString())
    }

    @Test
    fun `a removed readable entry doesn't come back`() =
        assertEquals("[]", AutomationJson.encode(emptyList(), AutomationJson.encode(listOf(readable))))

    @Test
    fun `a saved automation replaces an unreadable entry with its ID`() {
        val stored = """[{"id":"ok","name":"newer","script":"","triggers":[{"type":"FromTheFuture"}]}]"""
        assertEquals(AutomationJson.encode(listOf(readable)), AutomationJson.encode(listOf(readable), stored))
    }

    @Test
    fun `a damaged list is told apart from an empty one`() {
        assertTrue(AutomationJson.isDamaged("""[{"id":"x","na"""))
        assertNull(AutomationJson.ids("{not json"))
        assertFalse(AutomationJson.isDamaged("[]"))
        assertEquals(AutomationJson.encode(listOf(readable)), AutomationJson.encode(listOf(readable), "{not json"))
    }
}
