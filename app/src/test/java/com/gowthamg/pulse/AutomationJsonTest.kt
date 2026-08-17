package com.gowthamg.pulse

import org.junit.Assert.assertEquals
import org.junit.Test

class AutomationJsonTest {

    @Test
    fun `every trigger type survives a round trip`() {
        val automations = TRIGGER_TYPES.mapIndexed { i, trigger ->
            Automation(name = "a$i", trigger = trigger, script = "toast(\"hi\\n\")", enabled = i % 2 == 0)
        }
        assertEquals(automations, AutomationJson.decode(AutomationJson.encode(automations)))
    }

    @Test
    fun `unreadable entries are skipped without losing the rest`() {
        val good = Automation(id = "ok", name = "ok", trigger = Trigger.DailyTime(8, 5), script = "")
        val goodJson = AutomationJson.encode(listOf(good)).removeSurrounding("[", "]")
        val json = """[{"id":"x","name":"x","script":"","trigger":{"type":"FromTheFuture"}}, {"id":"y"}, 3, $goodJson]"""
        assertEquals(listOf(good), AutomationJson.decode(json))
    }

    @Test
    fun `corrupt json decodes to nothing`() =
        assertEquals(emptyList<Automation>(), AutomationJson.decode("{not json"))
}
