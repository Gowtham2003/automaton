package com.gowthamg.automaton.script

import androidx.javascriptengine.JavaScriptSandbox
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.store.StorageStore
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

    // core-js swaps this out to make its functions look built in. Only native functions have no prototype.
    @Test
    fun nothingThatWasThereIsReplaced() {
        assertEquals(listOf("false"), output("URL; console.log('prototype' in Function.prototype.toString);"))
    }

    @Test
    fun addressesAreTakenWhereTextIs() {
        // Refused for its scheme, so it arrived as text
        assertEquals(
            listOf("apps.openUrl() can't open file: links"),
            output("try { await atm.apps.openUrl(new URL('file:///none')) } catch (e) { console.log(e.message) }")
                .filterNot { it.startsWith("Warning: ") }
        )
        assertEquals("/a%20b?x=1", requested("await atm.http.get(new URL('a b?x=1', 'http://127.0.0.1:PORT/'))"))
    }

    // A script may use the name for itself, also on the global object
    @Test
    fun requestsWorkAfterAScriptOverwritesURLSearchParams() {
        assertEquals("/", requested("globalThis.URLSearchParams = 5; await atm.http.get('http://127.0.0.1:PORT/')"))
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
    private fun sent(options: String): Pair<String, String> =
        serve("await atm.http.post('http://127.0.0.1:PORT/', $options)").let { it.headers.getValue("content-type") to it.body }

    /** The path [script] asks for. */
    private fun requested(script: String): String = serve(script).line.split(' ')[1]

    private class Request(val line: String, val headers: Map<String, String>, val body: String)

    /** Runs [script], in which PORT is that of a server on the phone, and returns the one request it gets. */
    private fun serve(script: String): Request {
        var request: Request? = null
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 10_000
            val served = thread {
                server.accept().use {
                    val reader = it.getInputStream().bufferedReader()
                    val head = generateSequence { reader.readLine() }.takeWhile { line -> line.isNotEmpty() }.toList()
                    val headers = head.drop(1)
                        .associate { line -> line.substringBefore(':').lowercase() to line.substringAfter(':').trim() }
                    val body = CharArray(headers["content-length"]?.toInt() ?: 0)
                    var read = 0
                    while (read < body.size) read += reader.read(body, read, body.size - read)
                    request = Request(head.first(), headers, String(body))
                    it.getOutputStream()
                        .write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            }
            output(script.replace("PORT", server.localPort.toString()))
            served.join()
        }
        return checkNotNull(request)
    }

    // Loading takes a while, so a script that doesn't name them does without
    @Test
    fun theyAreOnlyAddedToAScriptThatNamesOne() {
        assertEquals(listOf("undefined"), output("console.log(typeof globalThis['U' + 'RL']);"))
        assertEquals(listOf("function"), output("// URL\nconsole.log(typeof globalThis['U' + 'RL']);"))
    }

    // The app loads the asset for a script that names one of these, so one it lacks would never be found
    @Test
    fun theAssetAddsJustTheNamesThatAreLookedFor() {
        val added = output(
            """
            // URL
            const added = Object.getOwnPropertyNames(globalThis);
            console.log(${WEB_API_NAMES.joinToString { "'$it'" }.let { "[$it]" }}.filter((n) => added.includes(n)).length);
            """
        )
        assertEquals(listOf(WEB_API_NAMES.size.toString()), added)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = context.assets.open(WEB_APIS_ASSET).bufferedReader().use { it.readText() }
        JavaScriptSandbox.createConnectedInstanceAsync(context).get().use { sandbox ->
            sandbox.createIsolate().use { isolate ->
                fun run(code: String) = isolate.evaluateJavaScriptAsync(code).get()
                run("globalThis.before = Object.getOwnPropertyNames(globalThis); ''")
                run(library)
                val new = run("Object.getOwnPropertyNames(globalThis).filter((n) => n !== 'before' && !before.includes(n)).join()")
                assertEquals(WEB_API_NAMES.toSet(), new.split(',').toSet())
            }
        }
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
