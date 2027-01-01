package com.gowthamg.automaton.model

import org.junit.Assert.assertEquals
import org.junit.Test

class NfcTagTest {

    private fun routine(name: String, tagId: String, enabled: Boolean) =
        Automation(name = name, enabled = enabled, triggers = listOf(Trigger.Nfc(tagId, "Desk")), script = "")

    @Test
    fun `the tag of a routine that is off isn't called unused`() {
        val routines = listOf(routine("Lamp", "04A1", enabled = false), routine("Fan", "0BB2", enabled = true))
        assertEquals("Lamp is turned off", routines.idleTagMessage("04A1"))
        assertEquals("No routine uses this NFC tag", routines.idleTagMessage("FFFF"))
    }

    @Test
    fun `all the routines that are off are named`() {
        val routines = listOf(routine("Lamp", "04A1", enabled = false), routine("Fan", "04A1", enabled = false))
        assertEquals("Lamp and Fan are turned off", routines.idleTagMessage("04A1"))
    }
}
