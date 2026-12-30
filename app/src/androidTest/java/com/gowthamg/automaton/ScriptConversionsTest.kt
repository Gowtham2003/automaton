package com.gowthamg.automaton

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
            "await storage.set(1,'a'); await storage.set(null,'b'); " +
                "console.log(await storage.get(1), await storage.get(null))"
        )
        assertEquals(listOf("a b"), output)
    }

    @Test
    fun textArgumentsAreConverted() {
        val details = mutableListOf<String>()
        run("toast(); toast(5); notify('x')", details)
        assertEquals(listOf("toast:undefined", "toast:5", "notify:x|undefined"), details)
    }

    @Test
    fun looseNumbersAreAccepted() {
        val output = run(
            "console.log((await sleep('10')).error, (await sleep(1.5)).error); " +
                "vibrate(); vibrate(0); vibrate('50'); setVolume(33.7); setVolume('50')"
        )
        assertEquals(listOf("undefined undefined"), output)
    }

    @Test
    fun sleepWithoutATimeDoesNotFailTheRun() {
        val output = run("await sleep(); await sleep(NaN); console.log('ok')")
        assertEquals(listOf("ok"), output)
    }

    @Test
    fun fetchTakesAnObjectBodyAndExtraOptions() {
        val output = run(
            "const r = await fetch('https://example.invalid', " +
                "{method:'POST', body:{a:1}, headers:{n:1}, timeout:5}); " +
                "console.log(r.error.includes('example.invalid'))"
        )
        assertEquals(listOf("true"), output)
    }
}
