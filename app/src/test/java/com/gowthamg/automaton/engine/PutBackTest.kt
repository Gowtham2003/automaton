package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.PhoneSetting
import com.gowthamg.automaton.model.PhoneSetting.BRIGHTNESS
import com.gowthamg.automaton.model.PhoneSetting.DO_NOT_DISTURB
import com.gowthamg.automaton.model.PhoneSetting.SOUND_MODE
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
        var dndOn = false
        override fun read(setting: PhoneSetting) = values[setting]
        override fun write(setting: PhoneSetting, value: String) {
            written += setting
            if (!ignoresWrites) values[setting] = value
        }
        override fun isDndOn() = dndOn
    }

    private class Saver(override var held: Held = Held()) : HeldSaver

    private val phone = FakePhone()
    private val store = Saver()
    private val putBack = PutBack(store, phone, now = { 100 }, bootCount = { 2 })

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
        assertTrue(store.held.settings.isEmpty())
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
}
