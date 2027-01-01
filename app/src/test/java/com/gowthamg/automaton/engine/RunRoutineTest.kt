package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PluginInfo
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.plugin.AutomatonPackage
import com.gowthamg.automaton.plugin.InvalidPackageException
import com.gowthamg.automaton.script.Gate
import com.gowthamg.automaton.script.SCRIPT_FUNCTIONS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RunRoutineTest {

    private fun routine(id: String, name: String = id.uppercase(), enabled: Boolean = true) =
        Automation(id = id, name = name, triggers = listOf(Trigger.Manual), script = "", enabled = enabled)

    private val routines = listOf(
        routine("a"), routine("b"), routine("c"), routine("d"), routine("off", enabled = false),
        routine("x1", "Twin"), routine("x2", "Twin")
    )

    private fun run(wanted: String, vararg chain: String) = routineToRun(routines, wanted, chain.toList()).id

    private fun problem(wanted: String, vararg chain: String) =
        assertThrows(IllegalStateException::class.java) { run(wanted, *chain) }.message

    @Test
    fun `found by ID or name, also from the Playground`() {
        assertEquals("b", run("b", "a"))
        assertEquals("b", run("B", "a"))
        assertEquals("a", run("a"))
    }

    @Test
    fun `chains end after three routines and never loop`() {
        assertEquals("c", run("c", "a", "b"))
        assertEquals("Routines can only run each other 3 deep", problem("d", "a", "b", "c"))
        assertEquals("A routine can't run itself", problem("a", "a"))
        assertEquals("“A” already ran in this chain of routines, so it would loop", problem("a", "a", "b"))
    }

    @Test
    fun `what can't be run says why`() {
        assertEquals("“OFF” is turned off", problem("off", "a"))
        assertEquals("There is no routine called “Gone”", problem("Gone", "a"))
        assertEquals("The routine to run was deleted", problem("123e4567-e89b-12d3-a456-426614174000", "a"))
        assertEquals("More than one routine is called “twin”", problem("twin", "a"))
    }

    @Test
    fun `plugins can't run routines, and a routine that does can't be exported`() {
        assertEquals(Gate.OwnScriptsOnly, SCRIPT_FUNCTIONS.single { it.name == "routine.run" }.gate)
        val automation = routine("a").copy(script = "atm.routine.run('b');")
        assertThrows(InvalidPackageException::class.java) {
            AutomatonPackage.write(automation, PluginInfo(id = "com.example.a", version = 1), Permissions())
        }
    }
}
