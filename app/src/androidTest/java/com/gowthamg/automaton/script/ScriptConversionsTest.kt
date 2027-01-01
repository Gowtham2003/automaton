package com.gowthamg.automaton.script

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** How what a script passes to its functions is converted. Scripts that rely on it must keep working. */
@RunWith(AndroidJUnit4::class)
class ScriptConversionsTest {

    /** Runs [script], fails on any error line and returns the output. */
    private fun run(script: String, details: MutableList<String> = mutableListOf()): List<String> {
        val lines = runBridgeScript(script, details = details)
        assertEquals(emptyList<JsBridge.OutputLine>(), lines.filter { it.isError })
        return lines.map { it.text }
    }

    @Test
    fun storageKeysAreConverted() {
        val output = run(
            "await atm.storage.set(1,'a'); await atm.storage.set(null,'b'); " +
                "console.log(await atm.storage.get(1), await atm.storage.get(null))"
        )
        assertEquals(listOf("a b"), output)
    }

    @Test
    fun textArgumentsAreConverted() {
        val details = mutableListOf<String>()
        run("atm.notify.toast(5); atm.notify.show(true)", details)
        assertEquals(listOf("toast:5", "notify:true|"), details)
    }

    @Test
    fun aMissingMainValueIsAnError() {
        val lines = runBridgeScript("atm.notify.toast(); await atm.time.sleep().catch(() => {});")
        assertEquals(
            listOf(JsBridge.OutputLine("\"text\" must be text", true)),
            lines.filter { it.isError }
        )
    }

    @Test
    fun optionsThatAreNotAnObjectAreRefused() {
        val lines = runBridgeScript("atm.sound.setVolume(50, 'ring');")
        assertEquals(listOf(true), lines.map { it.isError })
    }

    @Test
    fun looseNumbersAreAccepted() {
        val output = run(
            "await atm.time.sleep('10'); await atm.time.sleep(1.5); atm.device.vibrate(); " +
                "atm.device.vibrate(0); atm.device.vibrate('50'); atm.sound.setVolume(33.7); atm.sound.setVolume('50')"
        )
        assertEquals(listOf("(no output)"), output)
    }

    @Test
    fun aRequestTakesAnObjectAsItsBody() {
        val output = run(
            "await atm.http.post('https://example.invalid', {body:{a:1}, headers:{n:1}})" +
                ".catch(e => console.log(e.message.includes('example.invalid')));"
        )
        assertEquals("true", output.first())
    }
}
