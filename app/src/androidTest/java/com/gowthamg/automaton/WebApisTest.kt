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
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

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
    fun base64TakesEveryByte() {
        val lines = output(
            """
            const bytes = String.fromCharCode(...Array.from({ length: 256 }, (_, i) => i));
            console.log(atob(btoa(bytes)) === bytes);
            console.log(btoa(bytes).length);
            for (const bad of ['a', 'a=b=']) {
                try { atob(bad); console.log('taken') } catch (e) { console.log(e.name) }
            }
            """
        )
        assertEquals(listOf("true", "344", "InvalidCharacterError", "InvalidCharacterError"), lines)
    }

    @Test
    fun searchParamsWorkAsTheStandardSays() {
        val lines = output(
            """
            const p = new URLSearchParams('?b=2&a=1&b=%F0%9F%98%80');
            p.sort();
            console.log(String(p));
            console.log(p.size + ' ' + p.has('b') + ' ' + p.get('b') + ' ' + p.get('c'));
            p.delete('b');
            p.set('a', 'x y');
            p.append('c', '*~');
            for (const [key, value] of p) console.log(key + ':' + value);
            console.log(String(p));
            """
        )
        assertEquals(
            listOf("a=1&b=2&b=%F0%9F%98%80", "3 true 2 null", "a:x y", "c:*~", "a=x+y&c=*%7E"),
            lines
        )
    }

    // As fetch does: JSON would make "{}" of it
    @Test
    fun aRequestSendsSearchParamsAsAForm() {
        assertEquals(
            "application/x-www-form-urlencoded;charset=UTF-8" to "a=1+2",
            sent("{ body: new URLSearchParams({ a: '1 2' }) }")
        )
        assertEquals(
            "text/plain" to "a=1",
            sent("{ body: new URLSearchParams({ a: '1' }), headers: { 'content-type': 'text/plain' } }")
        )
    }

    /** The content type and body of what posting with [options] sends. */
    private fun sent(options: String): Pair<String, String> {
        var request = "" to ""
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 10_000
            val served = thread {
                server.accept().use {
                    val reader = it.getInputStream().bufferedReader()
                    val headers = generateSequence { reader.readLine() }.takeWhile { line -> line.isNotEmpty() }
                        .drop(1).associate { line -> line.substringBefore(':').lowercase() to line.substringAfter(':').trim() }
                    val body = CharArray(headers.getValue("content-length").toInt())
                    var read = 0
                    while (read < body.size) read += reader.read(body, read, body.size - read)
                    request = headers.getValue("content-type") to String(body)
                    it.getOutputStream()
                        .write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            }
            output("await atm.http.post('http://127.0.0.1:${server.localPort}/', $options)")
            served.join()
        }
        return request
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
