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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How a script's mistakes and unfinished calls end up, in the real sandbox. */
@RunWith(AndroidJUnit4::class)
class ScriptFailuresTest {

    private fun run(script: String, actions: List<Action>? = null): List<JsBridge.OutputLine> = runBlocking {
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            val manager = TriggerManager(InstrumentationRegistry.getInstrumentation().targetContext, scope)
            try {
                manager.runScript(script, storageOwner = "failures-test", actions = actions)
            } finally {
                manager.close()
                scope.cancel()
            }
        }
    }

    private fun assertMistake(line: String, lines: List<JsBridge.OutputLine>) {
        val error = lines.single()
        assertTrue(error.isError)
        assertTrue(error.text, error.text.startsWith("Mistake in the code: $line"))
        listOf("})();", "automaton-end", "__port").forEach { assertFalse(error.text, it in error.text) }
    }

    @Test
    fun syntaxErrorsNameTheUsersLine() {
        assertMistake("Line 2:", run("const a = 1;\nconst b = );"))
        assertMistake("Line 3:", run("if (true) {\n}\n}\nconsole.log(1);"))
        assertMistake("Unexpected end of input", run("bad("))
        val actions = listOf(Action.Vibrate, Action.RunCode("const a = 1;\nconst b = );", ""))
        assertMistake("Line 2:", run(actions.toScript(), actions))
    }

    @Test
    fun tooMuchMemoryFailsOnlyThatRun() {
        val lines = run("const a = []; while (true) a.push(new Array(1e6).fill(1.5));")
        assertTrue(lines.any { it.isError })
        assertEquals("alive", run("console.log('alive')").single().text)
    }

    @Test
    fun aCallThatIsNotAwaitedStillFinishes() {
        run("storage.set('k', 'kept');")
        assertEquals("kept", run("console.log(await storage.get('k'))").single().text)
    }

    @Test
    fun aSleepThatIsNotAwaitedDoesNotKeepTheRunGoing() {
        val started = System.nanoTime()
        run("await Promise.race([sleep(10), sleep(60000)]);")
        assertTrue(System.nanoTime() - started < 30_000_000_000)
    }
}
