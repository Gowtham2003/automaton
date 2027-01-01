package com.gowthamg.automaton.script

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.phone.OpenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What a badly written or hostile script can do, in the real sandbox. */
@RunWith(AndroidJUnit4::class)
class ScriptLimitsTest {

    private fun run(script: String): List<JsBridge.OutputLine> = runBlocking {
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            val manager = TriggerManager(InstrumentationRegistry.getInstrumentation().targetContext, scope)
            try {
                manager.runScript(script, storageOwner = "limits-test")
            } finally {
                manager.close()
                scope.cancel()
            }
        }
    }

    @Test
    fun messagesPostedByTheScriptDontCrash() {
        val lines = run(
            """
            __port.postMessage('not json');
            __port.postMessage('{}');
            __port.postMessage(new ArrayBuffer(4));
            console.log('still here');
            """
        )
        assertTrue(lines.any { it.text == "still here" })
        assertTrue(lines.any { it.isError })
    }

    @Test
    fun outputIsCapped() {
        val lines = run("for (let i = 0; i < 2000; i++) console.log('x'.repeat(100));")
        assertTrue(lines.sumOf { it.text.length } < MAX_OUTPUT + 100)
    }

    @Test
    fun fullStorageFailsTheRun() {
        val lines = run("await atm.storage.set('a', 'x'.repeat(600000));")
        assertEquals(listOf(true), lines.map { it.isError })
    }

    @Test
    fun tenFetchesAllAnswer() {
        val lines = run(
            """
            const all = await Promise.all(Array.from({ length: 10 }, () =>
                atm.http.request('https://example.invalid/').then(() => 'answered', e => e.message)));
            all.forEach(message => console.log(message));
            """
        )
        assertEquals(lines.toString(), 10, lines.count { !it.text.startsWith("Warning: ") })
        assertTrue(lines.toString(), lines.none { it.isError || "times in a run" in it.text })
    }

    @Test(timeout = 60_000)
    fun aHugeMessageIsRefused() {
        val refused = JsBridge.OutputLine("The script sent a message over 10,000,000 characters", true)
        // A command is dropped, and a call gets the error as its answer rather than never one
        val lines = run(
            """
            const huge = 'x'.repeat(10000001);
            atm.notify.toast(huge);
            try { await atm.storage.set('a', huge) } catch (e) { console.log(e.message) }
            """
        )
        assertEquals(listOf(refused, refused, JsBridge.OutputLine(refused.text, false)), lines)
    }

    @Test
    fun theTwentyFirstNotificationFailsTheRun() {
        val reached = mutableListOf<String>()
        val lines = runBridgeScript("for (let i = 0; i < 21; i++) atm.notify.show('t');", reached = reached)
        assertEquals(listOf(JsBridge.OutputLine("notify.show() can be used 20 times in a run", true)), lines)
        assertEquals(20, reached.size)
    }

    @Test
    fun aRefusedCallFailsTheRun() {
        // They are counted as they arrive on their threads, so any one of them may be the one refused
        val lines = run(
            """
            const all = await Promise.all(Array.from({ length: 501 }, () =>
                atm.http.request('nowhere').catch(e => e.message)));
            console.log(all.filter(e => e.startsWith('http.request()')).join('|'));
            """
        )
        val refused = "http.request() can be used 500 times in a run"
        assertEquals(listOf(JsBridge.OutputLine(refused, true), JsBridge.OutputLine(refused, false)), lines.take(2))
        assertTrue(lines.drop(2).all { !it.isError })
    }

    @Test
    fun anOpenOnTheLastLineStillHappens() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val opened = instrumentation.addMonitor(OpenActivity::class.java.name, null, false)
        // Keeps the browser from coming up
        val browser = instrumentation.addMonitor(
            IntentFilter(Intent.ACTION_VIEW).apply {
                addDataScheme("https")
                addCategory(Intent.CATEGORY_BROWSABLE)
            },
            Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true
        )
        try {
            val lines = run("atm.apps.openUrl('https://example.com')")
            // Read at once: the run has waited for it, so nothing is left to open
            assertNull(OpenActivity.request)
            assertEquals(1, opened.hits)
            assertTrue(lines.toString(), lines.none { it.isError })
            instrumentation.waitForIdleSync()
            assertEquals(1, browser.hits)
        } finally {
            instrumentation.removeMonitor(opened)
            instrumentation.removeMonitor(browser)
        }
    }
}
