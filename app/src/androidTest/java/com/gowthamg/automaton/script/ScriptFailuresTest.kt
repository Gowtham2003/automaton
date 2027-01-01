package com.gowthamg.automaton.script

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.plugin.OfficialPlugins
import com.gowthamg.automaton.store.StorageStore
import com.gowthamg.automaton.ui.common.appName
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
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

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
        run("atm.storage.set('k', 'kept');")
        assertEquals("kept", run("console.log(await atm.storage.get('k'))").single().text)
    }

    @Test
    fun aSleepThatIsNotAwaitedKeepsTheRunGoing() {
        val started = System.nanoTime()
        val line = run("atm.time.sleep(2000).then(() => console.log('slept'));").single()
        assertEquals("slept", line.text)
        assertTrue(System.nanoTime() - started >= 2_000_000_000)
    }

    @Test
    fun storageKeepsJsonValuesAndDeletes() {
        val output = run(
            "await atm.storage.set('a', { n: [1] }); console.log((await atm.storage.get('a')).n[0]); " +
                "console.log(await atm.storage.get('none', 7)); " +
                "await atm.storage.delete('a'); console.log(await atm.storage.get('a')); " +
                "await atm.storage.set('t', '123'); console.log(typeof await atm.storage.get('t'));"
        )
        assertEquals(listOf("1", "7", "null", "string"), output.map { it.text })
    }

    @Test
    fun storedTextThatIsNotJsonComesBackAsItIs() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking { StorageStore(context, "failures-test").set("old", "plain text") }
        assertEquals("plain text", run("console.log(await atm.storage.get('old'))").single().text)
    }

    @Test
    fun aValueJsonCannotHoldIsRefused() {
        val line = run("await atm.storage.set('b', undefined);").single()
        assertTrue(line.text, line.isError && "value" in line.text)
    }

    @Test
    fun aRequestGivesItsAnswerAndAFailedOneCarriesIt() {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    socket.use {
                        val reader = it.getInputStream().bufferedReader()
                        val first = reader.readLine()
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        val status = if ("/gone" in first) "404 X" else "200 OK"
                        it.getOutputStream().write(
                            "HTTP/1.1 $status\r\nX-Kind: a\r\nContent-Length: 7\r\nConnection: close\r\n\r\n{\"n\":1}".toByteArray()
                        )
                    }
                }
            }
            val url = "http://127.0.0.1:${server.localPort}"
            val output = run(
                "const r = await atm.http.get('$url/'); console.log(r.status, r.ok, r.headers['x-kind'], r.text, r.json().n); " +
                    "try { await atm.http.get('$url/gone') } catch (e) { console.log(e.status, e.response.json().n) }"
            )
            assertEquals(
                listOf("200 true a {\"n\":1} 1", "404 1", "Warning: http.request failed: The server answered 404"),
                output.map { it.text }
            )
        }
    }

    @Test
    fun theContextCannotBeChanged() {
        val output = run(
            "for (const change of [() => atm.context.trigger.type = 'x', () => atm.context.settings.a = 1]) " +
                "try { change() } catch (e) { console.log(e.name) } " +
                "console.log(atm.context.trigger.type, atm.context.settings.a, typeof context)"
        )
        assertEquals(listOf("TypeError", "TypeError", "manual undefined undefined"), output.map { it.text })
    }

    @Test
    fun everyOfficialPluginIsValidJavaScript() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val plugins = OfficialPlugins.load(context)
        assertEquals(15, plugins.size)
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            val manager = TriggerManager(context, scope)
            try {
                plugins.forEach { assertEquals(it.name, null, manager.syntaxProblem(it.script)) }
            } finally {
                manager.close()
                scope.cancel()
            }
        }
    }

    @Test
    fun anOptionThatIsUndefinedIsLeftOut() {
        val details = mutableListOf<String>()
        val lines = runBridgeScript("await atm.notify.show('a', { text: undefined });", details = details)
        assertEquals(listOf("notify:a|"), details)
        assertFalse(lines.toString(), lines.any { it.isError })
    }

    /** A bundled plugin's script, with what it would get from the app written in. */
    private fun plugin(id: String, settings: String, trigger: String): String = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        OfficialPlugins.load(context).single { it.info.id == "com.gowthamg.automaton.$id" }.script
            .replace("atm.context.settings", "($settings)").replace("atm.context.trigger", "($trigger)")
    }

    @Test
    fun anUrgentMessageWithOnlyATitleStillRings() {
        val reached = mutableListOf<String>()
        runBridgeScript(
            plugin("urgent-messages", "{showMessage: true}", "{type: 'notification', appName: 'Chat', title: 'Priya'}"),
            reached = reached
        )
        assertEquals(listOf("alarm"), reached)
    }

    @Test
    fun theReminderRingsAlsoWhenItCannotAsk() {
        val reached = mutableListOf<String>()
        val lines = runBridgeScript(
            plugin("daily-reminder", "{message: 'm'}", "{}"), reached = reached, askError = "Questions are off"
        )
        assertEquals(listOf("ask", "alarm"), reached)
        assertEquals(1, lines.count { it.isError })
    }

    @Test
    fun aFailedActionThatWasWaitedForDoesNotStopThoseAfterIt() {
        val reached = mutableListOf<String>()
        val actions = listOf(Action.SetWallpaper("nowhere", WallpaperScreen.BOTH), Action.Notify("after", ""))
        val lines = runBridgeScript(actions.toScript(), reached = reached)
        assertEquals(listOf("notify"), reached)
        assertEquals(lines.toString(), 1, lines.count { it.isError })
        assertFalse("Said twice: $lines", lines.any { it.text.startsWith("Warning: ") })
    }

    @Test
    fun aCallWithoutAnAnswerGivesUndefined() {
        val lines = runBridgeScript(
            "console.log(await atm.time.sleep(1), await atm.storage.set('void', 1), await atm.notify.toast('a'));" +
                "const first = await Promise.race([new Promise(r => atm.time.sleep(500).then(r)), atm.time.sleep(1)]);" +
                "console.log(first ? 'answered' : 'Too slow')"
        )
        assertEquals(listOf("undefined undefined undefined", "Too slow"), lines.map { it.text })
    }

    @Test
    fun aFailureInAChainNobodyCatchesFailsTheRun() {
        listOf(
            "atm.time.sleep(1).then(() => atm.sound.setVolume(200)); await atm.time.sleep(500);",
            "await atm.time.sleep(1).then(() => { atm.time.sleep(1).then(() => atm.sound.setVolume(200)) });" +
                " await atm.time.sleep(500);",
            "atm.time.sleep(1).then(() => { throw new Error('boom') }); await atm.time.sleep(500);",
            "atm.sound.setVolume(200).catch(e => { throw e }); await atm.time.sleep(500);",
            "atm.sound.setVolume(1).then(() => atm.sound.setVolume(200)); await atm.time.sleep(500);"
        ).forEach { script ->
            val lines = run(script)
            assertEquals("$script: $lines", 1, lines.count { it.isError })
            assertEquals("$script: $lines", 1, lines.size)
        }
    }

    @Test
    fun aChainThatIsCaughtOnlyLeavesAWarning() {
        val line = run(
            "await atm.time.sleep(1).then(() => atm.sound.setVolume(200)).then(x => x).catch(() => {});"
        ).single()
        assertFalse(line.text, line.isError)
    }

    @Test
    fun whatFailedCallsSayIsKeptOnlySoFar() {
        val long = run("await atm.notify.toast('a', 0); __post(99, 'notify.toast', { text: 'a', ['x'.repeat(100000)]: 1 });")
        assertTrue(long.toString().length.toString(), long.sumOf { it.text.length } < 1_000)
        val awaited = run("for (let i = 0; i < 110; i++) await atm.sound.setVolume(200).catch(() => {});")
        assertEquals(100, awaited.count { it.text.startsWith("Warning") })
        assertFalse(awaited.any { it.isError })
        // Also a late catch counts for those of which only the ID is kept
        val late = run(
            "const all = []; for (let i = 0; i < 110; i++) all.push(atm.sound.setVolume(200)); " +
                "await atm.time.sleep(500); all.forEach(call => call.catch(() => {}));"
        )
        assertEquals(100, late.count { !it.isError && it.text.startsWith("Warning") })
        assertEquals(0, late.count { it.isError })
        // Those nobody catches still fail the run, and only so many are spelled out
        val never = run("for (let i = 0; i < 110; i++) atm.sound.setVolume(200);")
        assertTrue(never.size.toString(), never.count { it.isError } in 1..101)
    }

    @Test
    fun getAndPostRefuseAMethod() {
        listOf("get", "post").forEach { verb ->
            val line = run("await atm.http.$verb('https://example.invalid', { method: 'PUT' });").single()
            assertTrue(line.text, line.isError && "Unknown option" in line.text && "method" in line.text)
        }
    }

    @Test
    fun aValueThatCannotBeSavedIsAnErrorThatCanBeCaught() {
        val output = run(
            "const loop = {}; loop.self = loop; " +
                "for (const value of [loop, undefined, 1n, () => 1]) " +
                "await atm.storage.set('k', value).catch(e => console.log(e.message));"
        )
        val refused = "\"value\" must be something JSON can hold"
        assertEquals(List(4) { refused }, output.map { it.text }.filterNot { it.startsWith("Warning") })
    }

    private val warning = "Warning: sound.setVolume failed: "

    @Test
    fun aCaughtErrorOnlyLeavesAWarning() {
        listOf(
            "try { await atm.sound.setVolume(200) } catch (e) {}",
            "atm.sound.setVolume(200).catch(() => {});",
            "atm.sound.setVolume(200).then(() => {}).catch(() => {});",
            "atm.sound.setVolume(200).finally(() => {}).catch(() => {});"
        ).forEach { script ->
            val line = run(script).single()
            assertFalse(script, line.isError)
            assertTrue(line.text, line.text.startsWith(warning))
        }
    }

    @Test
    fun anErrorNobodyCatchesFailsTheRunOnce() {
        listOf(
            "atm.sound.setVolume(200);",
            "await atm.sound.setVolume(200);",
            "atm.sound.setVolume(200).then(() => {});",
            "atm.sound.setVolume(200).finally(() => {});"
        ).forEach { script ->
            val line = run(script).single()
            assertTrue("$script: ${line.text}", line.isError)
            assertFalse(line.text, line.text.startsWith("Warning"))
        }
    }

    /** The sandbox can't tell, so it only shows as a warning. */
    @Test
    fun anErrorInAFunctionNobodyAwaitsIsAWarning() {
        val line = run("async function f() { await atm.sound.setVolume(200) } f(); await atm.time.sleep(500);").single()
        assertFalse(line.isError)
        assertTrue(line.text, line.text.startsWith(warning))
    }

    @Test
    fun aRefusedCallFailsTheRunEvenIfCaught() {
        val lines = runBridgeScript("try { await atm.notify.show('a') } catch (e) {}", Permissions())
        assertEquals(listOf(JsBridge.OutputLine("notify.show() needs the \"notify\" permission", true)), lines)
    }

    @Test
    fun callsThatAreNotAwaitedHappenInOrderBeforeAReturn() {
        val details = mutableListOf<String>()
        runBridgeScript("atm.notify.toast('1'); atm.notify.toast('2'); return;", details = details)
        assertEquals(listOf("toast:1", "toast:2"), details)
    }

    @Test
    fun anUnknownOptionIsNamed() {
        val lines = runBridgeScript("await atm.notify.show('a', { titel: 'b' })")
        assertEquals(listOf(JsBridge.OutputLine("Unknown argument: \"titel\"", true)), lines)
    }
}
