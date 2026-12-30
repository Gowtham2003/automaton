package com.gowthamg.automaton

import org.junit.Assert.assertEquals
import org.junit.Test

class UsbTriggerTest {

    @Test
    fun `it is saved and exported`() {
        val triggers = listOf(Trigger.UsbDevice(true), Trigger.UsbDevice(false))
        val automation = Automation(name = "Drive", triggers = triggers, script = "")

        assertEquals(listOf(automation), AutomationJson.decode(AutomationJson.encode(listOf(automation))))
        val exported = AutomatonPackage.write(automation, PluginInfo("a.b", 1), Permissions())
        assertEquals(triggers, AutomatonPackage.read(exported.inputStream()).toAutomation().triggers)
    }
}
