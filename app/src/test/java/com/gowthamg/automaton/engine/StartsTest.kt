package com.gowthamg.automaton.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartsTest {

    private val starts = Starts()

    @Test
    fun `an end stands if its trigger hasn't fired since`() {
        starts.fired("a", "screen")
        val stands = starts.watch()
        starts.fired("a", "wifi")
        starts.fired("b", "screen")
        assertTrue(stands("a", "screen"))
    }

    @Test
    fun `an end is stale once its trigger fires again`() {
        val stands = starts.watch()
        starts.fired("a", "screen")
        assertFalse(stands("a", "screen"))
    }
}
