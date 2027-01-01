package com.gowthamg.automaton.triggers

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Test

class SettlingTest {

    /** Ends the latest wait. */
    private var quiet = CompletableDeferred<Unit>()

    private val settling = Settling(
        launch = { _, block -> CoroutineScope(Dispatchers.Unconfined).launch(block = block) },
        wait = { CompletableDeferred<Unit>().also { quiet = it }.await() }
    )

    private val changes = mutableListOf<String>()
    private val value = SettledValue("wifi", settling)

    private fun report(reading: String) = value.report(reading) { old, new -> changes.add("$old > $new") }

    private fun settle() {
        quiet.complete(Unit)
    }

    @Test
    fun `only what a reading settles on is reported`() {
        report("none")
        report("cellular")
        assertEquals(emptyList<String>(), changes)
        settle()
        assertEquals(listOf("wifi > cellular"), changes)
    }

    @Test
    fun `dropping out and coming back is no change`() {
        report("none")
        report("wifi")
        settle()
        assertEquals(emptyList<String>(), changes)
    }

    @Test
    fun `repeating a reading doesn't start the wait again`() {
        report("none")
        val wait = quiet
        report("none")
        wait.complete(Unit)
        assertEquals(listOf("wifi > none"), changes)
    }

    @Test
    fun `nothing is reported once cancelled`() {
        report("none")
        value.cancel()
        settle()
        assertEquals(emptyList<String>(), changes)
    }
}
