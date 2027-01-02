package com.gowthamg.automaton.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpensOnlyByTapTest {

    private fun byTap(
        restricted: Boolean = true,
        opensWithoutTap: Boolean = false,
        event: String? = Trigger.NetworkChange.displayName,
        inForeground: Boolean = false
    ) = opensOnlyByTap(restricted, opensWithoutTap, event, inForeground)

    @Test
    fun `a plugin run by a trigger waits for a tap`() {
        assertTrue(byTap())
        assertTrue(byTap(event = EVENT_ROUTINE))
        assertTrue(byTap(event = null))
    }

    @Test
    fun `the user's own routines open directly`() {
        assertFalse(byTap(restricted = false))
    }

    @Test
    fun `the switch lets a plugin open directly`() {
        assertFalse(byTap(opensWithoutTap = true))
    }

    @Test
    fun `a run the user just started opens directly`() {
        SEEN_EVENTS.forEach { assertFalse(it, byTap(event = it)) }
    }

    @Test
    fun `nothing waits for a tap while the app is on screen`() {
        assertFalse(byTap(inForeground = true))
    }
}
