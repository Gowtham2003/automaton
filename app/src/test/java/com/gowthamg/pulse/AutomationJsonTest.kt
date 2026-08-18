package com.gowthamg.pulse

import org.junit.Assert.assertEquals
import org.junit.Test

class AutomationJsonTest {

    @Test
    fun `every trigger type survives a round trip`() {
        val automations = listOf(
            Automation(name = "all", triggers = TRIGGER_TYPES, script = "toast(\"hi\\n\")"),
            Automation(name = "off", triggers = TRIGGER_TYPES.take(1), script = "", enabled = false)
        )
        assertEquals(automations, AutomationJson.decode(AutomationJson.encode(automations)))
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
    fun `corrupt json decodes to nothing`() =
        assertEquals(emptyList<Automation>(), AutomationJson.decode("{not json"))
}
