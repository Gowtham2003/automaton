package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.PluginInfo
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.plugin.AutomatonPackage
import com.gowthamg.automaton.store.AutomationJson
import org.junit.Assert.assertEquals
import org.junit.Test

class ChargerTest {

    private fun on(source: PlugType) = Trigger.Charger(true, source)
    private fun off(source: PlugType) = Trigger.Charger(false, source)

    @Test
    fun `plugging in fires for any power and for that source`() =
        assertEquals(listOf(on(PlugType.ANY), on(PlugType.WIRELESS)), chargerTriggers(null, PlugType.WIRELESS))

    @Test
    fun `unplugging fires for any power and for the source that was lost`() =
        assertEquals(listOf(off(PlugType.ANY), off(PlugType.USB)), chargerTriggers(PlugType.USB, null))

    @Test
    fun `changing source without unplugging doesn't fire for any power`() =
        assertEquals(listOf(off(PlugType.AC), on(PlugType.WIRELESS)), chargerTriggers(PlugType.AC, PlugType.WIRELESS))

    @Test
    fun `an unknown source only counts as any power`() =
        assertEquals(listOf(on(PlugType.ANY)), chargerTriggers(null, PlugType.ANY))

    @Test
    fun `the source is saved and exported, and any power is left out`() {
        val triggers = PlugType.entries.map { Trigger.Charger(true, it) }
        val automation = Automation(name = "Pad", triggers = triggers, script = "")

        assertEquals(listOf(automation), AutomationJson.decode(AutomationJson.encode(listOf(automation))))
        val exported = AutomatonPackage.write(automation, PluginInfo("a.b", 1), Permissions())
        assertEquals(triggers, AutomatonPackage.read(exported.inputStream()).toAutomation().triggers)
    }

    @Test
    fun `a specific source has its own name for scripts`() {
        assertEquals("Charger connected", on(PlugType.ANY).displayName)
        assertEquals("Wireless charger disconnected", off(PlugType.WIRELESS).displayName)
    }

    @Test
    fun `a routine asking for any power and the one that changed runs once`() {
        val both = listOf(on(PlugType.ANY), on(PlugType.AC))
        assertEquals(listOf(on(PlugType.AC)), both.run(chargerTriggers(null, PlugType.AC)))
    }

    @Test
    fun `a change of source runs a routine for what was lost and for what came`() {
        val both = listOf(on(PlugType.WIRELESS), off(PlugType.AC))
        assertEquals(both, both.run(chargerTriggers(PlugType.AC, PlugType.WIRELESS)))
    }

    @Test
    fun `a disconnect reports the source that was lost`() {
        assertEquals("ac", sourceKey(off(PlugType.AC), PlugType.AC, PlugType.USB))
        assertEquals("usb", sourceKey(on(PlugType.USB), PlugType.AC, PlugType.USB))
        assertEquals(null, sourceKey(on(PlugType.ANY), null, PlugType.ANY))
    }

    private fun List<Trigger.Charger>.run(fired: List<Trigger.Charger>) =
        listOf(Automation(name = "Lamp", triggers = this, script = "")).runsFor { it in fired }.map { it.second }
}
