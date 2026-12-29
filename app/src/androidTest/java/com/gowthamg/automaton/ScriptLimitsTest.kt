package com.gowthamg.automaton

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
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
        val lines = run("await storage.set('a', 'x'.repeat(600000));")
        assertEquals(listOf(true), lines.map { it.isError })
    }
}
