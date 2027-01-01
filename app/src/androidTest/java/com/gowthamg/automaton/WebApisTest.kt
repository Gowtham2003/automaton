package com.gowthamg.automaton

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The web's own APIs, which web-apis.js gives every script. */
@RunWith(AndroidJUnit4::class)
class WebApisTest {

    /** Runs [script], fails on any error line and returns the output. */
    private fun output(script: String): List<String> {
        val lines = runBridgeScript(script)
        assertEquals(emptyList<JsBridge.OutputLine>(), lines.filter { it.isError })
        return lines.map { it.text }
    }

    @Test
    fun theyAreThere() {
        val lines = output(
            """
            const u = new URL('../b?x=1&x=2#h', 'https://user@ex.com:443/a/c');
            console.log(u.href);
            console.log(u.searchParams.getAll('x').join());
            console.log(String(new URLSearchParams({ a: 'b c&' })));
            console.log(btoa('hi') + ' ' + atob(' aGk '));
            console.log(JSON.stringify({ u: new URL('https://bücher.de') }));
            try { btoa('😀') } catch (e) { console.log(e.name) }
            console.log('__core-js_shared__' in globalThis);
            """
        )
        assertEquals(
            listOf(
                "https://user@ex.com/b?x=1&x=2#h", "1,2", "a=b+c%26", "aGk= hi",
                """{"u":"https://xn--bcher-kva.de/"}""", "InvalidCharacterError", "false"
            ),
            lines
        )
    }

    @Test
    fun aScriptMayUseTheNamesItself() {
        assertEquals(listOf("mine own"), output("const URL = 'mine'; function btoa() { return 'own'; } console.log(URL + ' ' + btoa());"))
    }

    @Test
    fun addressesAreTakenWhereTextIs() {
        val lines = output(
            """
            atm.clipboard.copy(new URL('https://example.com/a b'));
            console.log((await atm.base64.encode(new URL('https://e.com').href)).length > 0);
            console.log(Promise.resolve(1) instanceof (async () => {})().constructor);
            """
        )
        assertEquals(listOf("true", "true"), lines)
    }

    // The standard gives the kind of error, not its words
    @Test
    fun aBadAddressIsATypeError() {
        assertEquals(listOf("TypeError"), output("try { new URL('nope') } catch (e) { console.log(e.name) }"))
        assertEquals(1, runBridgeScript("new URL('nope');").count { it.isError })
    }

    @Test
    fun manyRunsAtOnce() = runBlocking {
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            // One manager: a process can have only one sandbox
            val manager = TriggerManager(
                InstrumentationRegistry.getInstrumentation().targetContext, scope,
                onToast = { _, _ -> }, onNotify = { _, _, _, _ -> }
            )
            try {
                val runs = List(10) {
                    async { manager.runScript("console.log(new URL('https://e.com').host)", storageOwner = StorageStore.EDITOR) }
                }
                assertEquals(List(10) { listOf(JsBridge.OutputLine("e.com", false)) }, runs.awaitAll())
            } finally {
                manager.close()
                scope.cancel()
            }
        }
    }
}
