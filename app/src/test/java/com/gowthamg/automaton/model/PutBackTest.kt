package com.gowthamg.automaton.model

import com.gowthamg.automaton.model.PhoneSetting.DO_NOT_DISTURB
import com.gowthamg.automaton.model.PhoneSetting.SOUND_MODE
import com.gowthamg.automaton.model.PhoneSetting.TORCH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PutBackTest {

    private fun Held.change(routine: String, from: String, to: String, dndOn: Boolean = false) =
        changing(routine, SOUND_MODE, from, dndOn).changed(routine, SOUND_MODE, to)

    private fun Held.end(routine: String, current: String?, dndOn: Boolean = false) =
        release(routine, SOUND_MODE, current, dndOn)

    private val vibrating = Held().change("a", "normal", "vibrate")

    /** a made it vibrate, then b made it silent. */
    private val stacked = vibrating.change("b", "vibrate", "silent")

    @Test
    fun `puts the original back`() {
        val release = vibrating.end("a", "vibrate")
        assertEquals(Outcome.Write("normal"), release.outcome)
        assertTrue(release.held.settings.isEmpty())
    }

    @Test
    fun `leaves a hand change alone`() {
        val release = vibrating.end("a", "silent")
        assertEquals(Outcome.LeftAlone, release.outcome)
        assertTrue(release.held.settings.isEmpty())
    }

    @Test
    fun `the newest ending gives the one before it its value`() {
        assertEquals(Outcome.Write("vibrate"), stacked.end("b", "silent").outcome)
    }

    @Test
    fun `an older one ending changes nothing now`() {
        val release = stacked.end("a", "silent")
        assertEquals(Outcome.Unchanged, release.outcome)
        assertEquals(Outcome.Write("normal"), release.held.end("b", "silent").outcome)
    }

    @Test
    fun `a hand change before a new holder starts a new record`() {
        val held = vibrating.change("b", "silent", "vibrate")
        assertEquals(Outcome.Write("silent"), held.end("b", "vibrate").outcome)
        assertEquals(Outcome.Unchanged, held.end("a", "vibrate").outcome)
    }

    @Test
    fun `the same routine running again keeps the original`() {
        val held = vibrating.change("a", "vibrate", "vibrate")
        assertEquals(Outcome.Write("normal"), held.end("a", "vibrate").outcome)
    }

    @Test
    fun `do not disturb on before keeps the sound mode`() {
        val held = Held().change("a", "normal", "vibrate", dndOn = true)
        assertEquals(Outcome.LeftAlone, held.end("a", "vibrate").outcome)
    }

    @Test
    fun `vibrate is left alone while do not disturb is on`() {
        assertEquals(Outcome.LeftAlone, vibrating.end("a", "vibrate", dndOn = true).outcome)
    }

    @Test
    fun `silent is put back with the do not disturb it turned on`() {
        val held = Held().change("a", "normal", "silent")
        assertEquals(Outcome.Write("normal"), held.end("a", "silent", dndOn = true).outcome)
    }

    @Test
    fun `a value that was never read back counts as unchanged`() {
        val held = Held().changing("a", SOUND_MODE, "normal", false)
        assertEquals(Outcome.Write("normal"), held.end("a", "anything").outcome)
    }

    @Test
    fun `a setting that can't be read counts as unchanged`() {
        val held = Held().changing("a", TORCH, "off", false).changed("a", TORCH, "on")
        assertEquals(Outcome.Write("off"), held.release("a", TORCH, null, false).outcome)
    }

    @Test
    fun `a routine holds until none of its triggers does`() {
        val held = vibrating.started("a", "wifi", 1).started("a", "bluetooth", 2).ended("a", "wifi")
        assertEquals(setOf("bluetooth"), held.starts["a"]?.keys)
        assertFalse(held.isPending("a"))
        assertTrue(held.ended("a", "bluetooth").isPending("a"))
    }

    @Test
    fun `each start has its own time, which starting again moves`() {
        val held = Held().started("a", "wifi", 1).started("a", "time", 2).started("a", "wifi", 3)
        assertEquals(mapOf("wifi" to 3L, "time" to 2L), held.starts["a"])
    }

    @Test
    fun `survives being saved`() {
        val held = stacked.started("a", "wifi", 5)
            .changing("c", DO_NOT_DISTURB, "off", false).copy(boot = 3)
        assertEquals(held, HeldJson.decode(HeldJson.encode(held)))
        assertEquals(Held(), HeldJson.decode(null))
        assertEquals(Held(), HeldJson.decode("not json"))
    }
}
