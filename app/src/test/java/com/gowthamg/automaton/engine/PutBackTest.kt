package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.PhoneSetting
import com.gowthamg.automaton.model.PhoneSetting.BRIGHTNESS
import com.gowthamg.automaton.model.PhoneSetting.DO_NOT_DISTURB
import com.gowthamg.automaton.model.PhoneSetting.SOUND_MODE
import com.gowthamg.automaton.model.PhoneSetting.TORCH
import com.gowthamg.automaton.model.PhoneSetting.VOLUME_RING
import com.gowthamg.automaton.phone.PhoneStates
import com.gowthamg.automaton.store.HeldSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PutBackTest {

    private class FakePhone : PhoneStates {
        val values = mutableMapOf(
            SOUND_MODE to "normal", DO_NOT_DISTURB to "off", BRIGHTNESS to "manual:100", VOLUME_RING to "5"
        )
        val written = mutableListOf<PhoneSetting>()
        var ignoresWrites = false

        /** As a system setting that the phone doesn't have. */
        var unreadable: PhoneSetting? = null
        var dndOn = false

        /** How long Do Not Disturb takes to change, as before Android 14. */
        var lag = 0
        private var coming: String? = null

        fun pause() {
            if (coming != null && --lag <= 0) {
                values[DO_NOT_DISTURB] = coming!!
                coming = null
            }
        }

        // Silent and vibrate mute the ring stream, and giving it a volume unmutes it
        override fun read(setting: PhoneSetting) =
            if (setting == unreadable) error("no such setting") else if (setting == VOLUME_RING && values[SOUND_MODE] != "normal") "0" else values[setting]

        override fun write(setting: PhoneSetting, value: String) {
            written += setting
            if (ignoresWrites) return
            if (setting == DO_NOT_DISTURB && lag > 0) coming = value
            else values[setting] = value
            if (setting == VOLUME_RING && value != "0") values[SOUND_MODE] = "normal"
        }
        override fun isDndOn() = dndOn
    }

    private class Saver(override var held: Held = Held()) : HeldSaver

    private val phone = FakePhone()
    private val store = Saver()
    private val putBack = PutBack(store, phone, now = { 100 }, bootCount = { 2 }, pause = phone::pause)

    /** As a script does it. */
    private fun write(routine: String, setting: PhoneSetting, value: String) =
        putBack.recorder(routine).record(setting) { phone.write(setting, value) }

    private fun run(setting: PhoneSetting, value: String) =
        putBack.recorder("a").record(setting) { phone.values[setting] = value }

    @Test
    fun `a run that fails after a change is still put back`() {
        putBack.begin("a", "wifi")
        run(BRIGHTNESS, "auto")
        runCatching { error("the rest of the script failed") }
        assertTrue(putBack.ended("a", "wifi"))
        assertEquals(listOf(BRIGHTNESS), putBack.release("a").put)
        assertEquals("manual:100", phone.values[BRIGHTNESS])
        assertEquals(Held(boot = 2), store.held)
    }

    @Test
    fun `a write that throws leaves no record`() {
        assertThrows(IllegalStateException::class.java) {
            putBack.recorder("a").record(BRIGHTNESS) { error("no access") }
        }
        assertTrue(store.held.settings.isEmpty())
    }

    @Test
    fun `the value is saved before it is changed`() {
        putBack.recorder("a").record(BRIGHTNESS) {
            assertEquals("manual:100", store.held.settings.getValue(BRIGHTNESS).original)
        }
    }

    @Test
    fun `what reads back is what was set`() {
        // Android can report another mode than the one written
        putBack.recorder("a").record(SOUND_MODE) { phone.values[SOUND_MODE] = "silent" }
        assertEquals(listOf(SOUND_MODE), putBack.release("a").put)
        assertEquals("normal", phone.values[SOUND_MODE])
    }

    @Test
    fun `a zero ring volume under vibrate is not noted`() {
        phone.values[SOUND_MODE] = "vibrate"
        phone.values[VOLUME_RING] = "0"
        run(VOLUME_RING, "4")
        // The sound mode is noted instead, which the volume changes
        assertEquals(setOf(SOUND_MODE), store.held.settings.keys)
        assertEquals("4", phone.values[VOLUME_RING])
    }

    @Test
    fun `a write that doesn't take stays held`() {
        putBack.begin("a", "wifi")
        run(BRIGHTNESS, "auto")
        phone.ignoresWrites = true
        assertEquals(listOf(BRIGHTNESS), putBack.release("a").failed)
        assertEquals(listOf("a"), putBack.pending())
        phone.ignoresWrites = false
        assertEquals(listOf(BRIGHTNESS), putBack.release("a").put)
        assertEquals(emptyList<String>(), putBack.pending())
    }

    @Test
    fun `do not disturb is released before the sound mode`() {
        run(SOUND_MODE, "vibrate")
        run(DO_NOT_DISTURB, "priority")
        putBack.release("a")
        assertEquals(listOf(DO_NOT_DISTURB, SOUND_MODE), phone.written)
    }

    @Test
    fun `do not disturb of its own doesn't count as on before`() {
        run(DO_NOT_DISTURB, "priority")
        phone.dndOn = true
        run(SOUND_MODE, "silent")
        assertEquals(false, store.held.settings.getValue(SOUND_MODE).dndWasOn)
    }

    @Test
    fun `a setting already as the original is not listed`() {
        run(BRIGHTNESS, "manual:100")
        val report = putBack.release("a")
        assertEquals(emptyList<PhoneSetting>(), report.put + report.leftAlone + report.failed)
        assertTrue(store.held.settings.isEmpty())
    }

    @Test
    fun `a change Android applies late is still noted and put back`() {
        phone.lag = 3
        write("a", DO_NOT_DISTURB, "priority")
        assertEquals("priority", store.held.settings.getValue(DO_NOT_DISTURB).holders.single().set)
        phone.lag = 3
        val report = putBack.release("a")
        assertEquals(listOf(DO_NOT_DISTURB), report.put)
        assertEquals(emptyList<PhoneSetting>(), report.failed + report.leftAlone)
        assertEquals("off", phone.values[DO_NOT_DISTURB])
    }

    @Test
    fun `routines holding a setting that can't be read stay stacked`() {
        write("night", TORCH, "on")
        write("charging", TORCH, "on")
        putBack.release("charging")
        assertEquals("on", phone.values[TORCH])
        putBack.release("night")
        assertEquals("off", phone.values[TORCH])
    }

    @Test
    fun `ring volume set from vibrate goes back to vibrate`() {
        phone.values[SOUND_MODE] = "vibrate"
        write("a", VOLUME_RING, "4")
        assertEquals("normal", phone.values[SOUND_MODE])
        putBack.release("a")
        assertEquals("vibrate", phone.values[SOUND_MODE])
    }

    @Test
    fun `ring volume is put back before the phone goes back to vibrate`() {
        phone.values[SOUND_MODE] = "vibrate"
        write("a", SOUND_MODE, "normal")
        write("a", VOLUME_RING, "7")
        val report = putBack.release("a")
        assertEquals(emptyList<PhoneSetting>(), report.leftAlone)
        assertEquals("vibrate", phone.values[SOUND_MODE])
        assertEquals("5", phone.values[VOLUME_RING])
    }

    @Test
    fun `a start counts from when it was due`() {
        putBack.begin("a", "time", since = 40)
        assertEquals(40L, store.held.starts["a"]?.get("time"))
    }

    @Test
    fun `ends that are due can be put back on their own`() {
        putBack.begin("a", "time")
        write("a", BRIGHTNESS, "auto")
        assertEquals(listOf(BRIGHTNESS), putBack.endDue("a", listOf("time"))?.put)
        assertEquals("manual:100", phone.values[BRIGHTNESS])
    }

    @Test
    fun `nothing is put back while another start holds`() {
        putBack.begin("a", "time")
        putBack.begin("a", "wifi")
        write("a", BRIGHTNESS, "auto")
        assertEquals(null, putBack.endDue("a", listOf("time")))
        assertEquals("auto", phone.values[BRIGHTNESS])
    }


    @Test
    fun `a setting that can't be read is still changed`() {
        phone.unreadable = BRIGHTNESS
        run(BRIGHTNESS, "auto")
        assertEquals("auto", phone.values[BRIGHTNESS])
        assertTrue(store.held.settings.isEmpty())
    }

    @Test
    fun `only what a routine holds is read when it lets go`() {
        run(SOUND_MODE, "vibrate")
        phone.unreadable = BRIGHTNESS
        assertEquals(listOf(SOUND_MODE), putBack.release("a").put)
    }

    @Test
    fun `a held setting that can't be read any more stays held`() {
        run(BRIGHTNESS, "auto")
        phone.unreadable = BRIGHTNESS
        assertEquals(listOf(BRIGHTNESS), putBack.release("a").failed)
        assertEquals(listOf("a"), putBack.pending())
    }

    @Test
    fun `changing it back by hand is not reported`() {
        run(BRIGHTNESS, "auto")
        phone.values[BRIGHTNESS] = "manual:100"
        val report = putBack.release("a")
        assertEquals(emptyList<PhoneSetting>(), report.put + report.leftAlone + report.failed)
        assertTrue(store.held.settings.isEmpty())
    }

}
