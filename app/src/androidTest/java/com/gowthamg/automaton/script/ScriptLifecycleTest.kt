package com.gowthamg.automaton.script

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.contains
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * When a run ends, in the real sandbox: once nothing can happen any more. The numbers are those of the
 * behaviours in the run lifecycle contract. A run that doesn't end fails its test long before the run's own
 * time is up.
 */
@RunWith(AndroidJUnit4::class)
class ScriptLifecycleTest {

    private val reached = mutableListOf<String>()
    private val details = mutableListOf<String>()

    private fun run(script: String, permissions: Permissions? = null) =
        runBridgeScript(script, permissions, reached, details)

    private fun output(vararg texts: String) = texts.map { JsBridge.OutputLine(it, false) }

    private fun millisOf(block: () -> Unit): Long {
        val started = System.nanoTime()
        block()
        return (System.nanoTime() - started) / 1_000_000
    }

    // 1

    @Test(timeout = 60_000)
    fun callbacksRunAfterACommandAndACallNobodyAwaits() {
        val lines = run(
            "atm.notify.toast('a').then(() => console.log('command')); " +
                "atm.storage.get('none').then(() => console.log('call'));"
        )
        assertEquals(listOf("toast:a"), details)
        assertEquals(lines.toString(), output("call", "command"), lines.sortedBy { it.text })
    }

    @Test(timeout = 60_000)
    fun aChainNobodyAwaitsRunsToItsLastStep() {
        val lines = run(
            "atm.time.sleep(1)" +
                ".then(() => atm.storage.set('chain', 'stored'))" +
                ".then(() => atm.storage.get('chain'))" +
                ".then((value) => atm.notify.toast(value))" +
                ".then(() => atm.time.sleep(50))" +
                ".finally(() => console.log('end'));"
        )
        assertEquals(listOf("toast:stored"), details)
        assertEquals(output("end"), lines)
    }

    @Test(timeout = 60_000)
    fun aSleepThatLostARaceKeepsTheRunGoing() {
        lateinit var lines: List<JsBridge.OutputLine>
        val millis = millisOf {
            lines = run(
                "const long = atm.time.sleep(2000).then(() => console.log('lost')); " +
                    "await Promise.race([atm.time.sleep(10), long]); console.log('won');"
            )
        }
        assertEquals(output("won", "lost"), lines)
        assertTrue("$millis ms", millis >= 2_000)
    }

    @Test(timeout = 60_000)
    fun aQuestionNobodyAwaitsIsAskedAndItsCallbackRuns() {
        val lines = run("atm.ask.choice('q').then((answer) => console.log('answer', answer));")
        assertEquals(listOf("ask"), reached)
        assertEquals(output("answer null"), lines)
    }

    // 2

    @Test(timeout = 60_000)
    fun aRejectionNothingFollowsAfterThenFailsTheRunOnce() {
        listOf(
            "atm.sound.setVolume(200).then(() => {});",
            "atm.sound.setVolume(200).then((x) => x).then((x) => x).finally(() => {});",
            // Two branches fail with the same error
            "const call = atm.sound.setVolume(200); call.then(() => {}); call.then(() => {});"
        ).forEach { script ->
            val lines = run(script)
            assertEquals("$script: $lines", 1, lines.size)
            assertTrue("$script: $lines", lines.single().isError)
        }
    }

    @Test(timeout = 60_000)
    fun aLateCatchLeavesOneWarning() {
        listOf(
            "const call = atm.sound.setVolume(200); await atm.time.sleep(200); call.catch(() => {});",
            "const chain = atm.sound.setVolume(200).then(() => {}); await atm.time.sleep(200); chain.catch(() => {});",
            // Attached by a callback, after the script's own code is over
            "const call = atm.sound.setVolume(200); atm.time.sleep(200).then(() => call.catch(() => {}));"
        ).forEach { script ->
            val lines = run(script)
            assertEquals("$script: $lines", 1, lines.size)
            val line = lines.single()
            assertFalse("$script: $lines", line.isError)
            assertTrue(line.text, line.text.startsWith("Warning: sound.setVolume failed: "))
        }
    }

    // 3

    @Test(timeout = 60_000)
    fun anErrorInTheScriptStopsLaterCallbacks() {
        val lines = run(
            "atm.time.sleep(500).then(() => atm.notify.toast('slept')); " +
                "atm.storage.get('none').then(() => atm.notify.toast('read')); " +
                "atm.notify.toast('before'); throw new Error('boom');"
        )
        assertEquals(listOf("toast:before"), details)
        assertEquals(listOf(JsBridge.OutputLine("boom", true)), lines)
    }

    @Test(timeout = 60_000)
    fun aCallSentBeforeAnErrorStillFinishes() {
        val value = System.nanoTime().toString()
        run("atm.storage.set('before-error', '$value'); throw new Error('boom');")
        assertEquals(output(value), run("console.log(await atm.storage.get('before-error'));"))
    }

    // 4

    @Test(timeout = 60_000)
    fun waitingForWhatCanNeverHappenFailsQuickly() {
        lateinit var lines: List<JsBridge.OutputLine>
        val millis = millisOf { lines = run("await new Promise(() => {});") }
        assertEquals(listOf(JsBridge.OutputLine(STUCK, true)), lines)
        assertTrue("$millis ms", millis < 30_000)
    }

    @Test(timeout = 60_000)
    fun whatIsStillGoingOnHappensBeforeTheRunIsStuck() {
        val lines = run(
            "atm.time.sleep(500).then(() => console.log('slept')); console.log('started'); " +
                "await new Promise(() => {}); console.log('never');"
        )
        assertEquals(output("started", "slept") + JsBridge.OutputLine(STUCK, true), lines)
    }

    @Test(timeout = 60_000)
    fun aPromiseThatNeverSettlesAndNobodyAwaitsIsFine() {
        val lines = run(
            "new Promise(() => {}).then(() => console.log('never')); " +
                "(async () => { await new Promise(() => {}) })(); console.log('done');"
        )
        assertEquals(output("done"), lines)
    }

    @Test(timeout = 60_000)
    fun aScriptWithoutAnyCallFinishes() {
        assertEquals(output("done"), run("console.log('done');"))
        assertEquals(output("(no output)"), run(""))
    }

    // 5

    @Test(timeout = 60_000)
    fun anErrorInAFunctionNobodyAwaitsDoesNotFailTheRun() {
        val lines = run("async function f() { await atm.sound.setVolume(200) } f();")
        assertEquals(lines.toString(), 1, lines.size)
        assertFalse(lines.toString(), lines.single().isError)
        assertTrue(lines.toString(), lines.single().text.startsWith("Warning: sound.setVolume failed: "))
    }

    // 6

    @Test(timeout = 60_000)
    fun returnLeavesCallsAndCallbacksToFinish() {
        val lines = run(
            "atm.time.sleep(500).then(() => atm.notify.toast('later')).then(() => console.log('after')); " +
                "atm.notify.toast('now'); return;"
        )
        assertEquals(listOf("toast:now", "toast:later"), details)
        assertEquals(output("after"), lines)
    }

    // 7

    @Test(timeout = 60_000)
    fun whatAScriptMustNotHaveDoesNotExist() {
        val types = "typeof WebAssembly, typeof Atomics, typeof FinalizationRegistry, typeof android, " +
            "typeof globalThis.android"
        val lines = run("console.log($types); atm.time.sleep(1).then(() => console.log($types));")
        val none = List(5) { "undefined" }.joinToString(" ")
        assertEquals(output(none, none), lines)
    }

    // 9

    @Test(timeout = 60_000)
    fun runningOutOfMemoryInACallbackFailsTheRunAtOnce() {
        lateinit var lines: List<JsBridge.OutputLine>
        val millis = millisOf {
            lines = run(
                "atm.time.sleep(10).then(() => { const a = []; while (true) a.push(new Array(1e6).fill(1.5)); });"
            )
        }
        val error = lines.single { it.isError }.text
        assertTrue(error, error.contains("memory", ignoreCase = true) || error.contains("sandbox", ignoreCase = true))
        assertTrue("$millis ms", millis < 30_000)
        assertEquals(output("alive"), run("console.log('alive')"))
    }

    // 10

    @Test(timeout = 60_000)
    fun aCallRefusedInACallbackFailsTheRunEvenIfCaught() {
        val lines = run(
            "atm.time.sleep(50).then(() => atm.notify.show('a')).catch(() => {});", Permissions()
        )
        assertEquals(emptyList<String>(), reached)
        assertEquals(listOf(JsBridge.OutputLine("notify.show() needs the \"notify\" permission", true)), lines)
    }

    @Test(timeout = 60_000)
    fun aLimitHoldsForCallsFromCallbacks() {
        val lines = run(
            "atm.time.sleep(1).then(() => { for (let i = 0; i < 4; i++) atm.alarm.ring('t').catch(() => {}) });"
        )
        assertEquals(List(3) { "alarm" }, reached)
        assertEquals(listOf(JsBridge.OutputLine("alarm.ring() can be used 3 times in a run", true)), lines)
    }

    // Found in review

    @Test(timeout = 60_000)
    fun aCommentOnTheLastLineDoesNotSwallowWhatComesAfterTheScript() {
        assertEquals(output("x"), run("console.log('x') // the end"))
    }

    @Test(timeout = 60_000)
    fun aThrownValueWithoutATextFailsTheRunAtOnce() {
        for (script in listOf(
            "throw Object.create(null);",
            "atm.time.sleep(1).then(() => { throw Object.create(null) });",
        )) {
            val lines = run(script)
            assertEquals("$script $lines", listOf(true), lines.map { it.isError })
            assertFalse("$script $lines", lines.single().text == STUCK)
        }
    }

    @Test(timeout = 60_000)
    fun aCaughtCallThatFailsAfterTheScriptFailedIsOnlyAWarning() {
        val lines = run("atm.http.get('https://example.invalid').catch(() => {}); throw new Error('boom');")
        assertEquals(lines.toString(), listOf("boom"), lines.filter { it.isError }.map { it.text })
        assertTrue(lines.toString(), lines.any { it.text.startsWith("Warning: http.request failed") })
    }

    private companion object {
        const val STUCK = "The script is waiting for something that can never happen"
    }
}
