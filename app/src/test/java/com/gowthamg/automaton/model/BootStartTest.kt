package com.gowthamg.automaton.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootStartTest {
    private val later = 10 * 60_000L

    @Test
    fun `a restart Android never started us after is missed`() {
        assertTrue(bootWasMissed(boot = 5, firstSeen = 4, started = 0, dismissed = 0, uptimeMs = later))
        assertTrue("started after an earlier one only", bootWasMissed(6, firstSeen = 4, started = 5, dismissed = 0, uptimeMs = later))
    }

    @Test
    fun `nothing is missed without a restart since the app was first opened`() {
        assertFalse(bootWasMissed(boot = 4, firstSeen = 4, started = 0, dismissed = 0, uptimeMs = later))
    }

    @Test
    fun `a restart Android started us after is not missed`() {
        assertFalse(bootWasMissed(boot = 5, firstSeen = 4, started = 5, dismissed = 0, uptimeMs = later))
    }

    @Test
    fun `the start may still be on its way just after a restart`() {
        assertFalse(bootWasMissed(boot = 5, firstSeen = 4, started = 0, dismissed = 0, uptimeMs = 2 * 60_000L))
    }

    @Test
    fun `dismissing holds until the next restart that is missed`() {
        assertFalse(bootWasMissed(boot = 5, firstSeen = 4, started = 0, dismissed = 5, uptimeMs = later))
        assertTrue(bootWasMissed(boot = 6, firstSeen = 4, started = 0, dismissed = 5, uptimeMs = later))
    }
}
