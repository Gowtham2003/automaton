package com.gowthamg.automaton

import com.gowthamg.automaton.script.Args
import com.gowthamg.automaton.script.Call
import com.gowthamg.automaton.script.Command
import com.gowthamg.automaton.script.Dispatcher
import com.gowthamg.automaton.script.Gate
import com.gowthamg.automaton.script.Phone
import com.gowthamg.automaton.script.RunContext
import com.gowthamg.automaton.script.SCRIPT_FUNCTIONS
import com.gowthamg.automaton.script.functionsNeeding
import com.gowthamg.automaton.ui.FUNCTIONS
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import kotlin.coroutines.CoroutineContext

private object AtOnce : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
}

class FunctionsTest {

    /** A free function's reason is only for readers of the code. */
    private val free = Gate.Free("")

    private val gates = mapOf(
        "toast" to free, "vibrate" to free, "torch" to free, "showOnWidget" to free,
        "sleep" to free, "storageGet" to free, "storageSet" to free,
        "notify" to Gate.Needs(Permission.NOTIFY),
        "ask" to Gate.Needs(Permission.NOTIFY),
        "askText" to Gate.Needs(Permission.NOTIFY),
        "getDeviceInfo" to Gate.Needs(Permission.DEVICE_INFO),
        "alarm" to Gate.Needs(Permission.SOUND),
        "mediaControl" to Gate.Needs(Permission.SOUND),
        "setVolume" to Gate.Needs(Permission.SOUND),
        "setSoundMode" to Gate.Needs(Permission.SOUND),
        "setDoNotDisturb" to Gate.Needs(Permission.SOUND),
        "speak" to Gate.Needs(Permission.SOUND),
        "openUrl" to Gate.Needs(Permission.OPEN),
        "openApp" to Gate.Needs(Permission.OPEN),
        "copyText" to Gate.Needs(Permission.CLIPBOARD),
        "setBrightness" to Gate.Needs(Permission.DISPLAY),
        "setScreenTimeout" to Gate.Needs(Permission.DISPLAY),
        "getNowPlaying" to Gate.Needs(Permission.NOW_PLAYING),
        "fetch" to Gate.ByAddress,
        "runRoutine" to Gate.OwnScriptsOnly
    )

    /** Every argument each wrapper sends, with a value that is accepted. */
    private val arguments: Map<String, Map<String, Any>> = mapOf(
        "toast" to mapOf("msg" to "m"),
        "vibrate" to mapOf("ms" to 1),
        "torch" to mapOf("on" to true),
        "showOnWidget" to mapOf("text" to "t"),
        "sleep" to mapOf("ms" to 1),
        "storageGet" to mapOf("key" to "k"),
        "storageSet" to mapOf("key" to "k", "value" to "v"),
        "notify" to mapOf("title" to "t", "body" to "b"),
        "ask" to mapOf("question" to "q", "buttons" to JSONArray(listOf("a")), "text" to ""),
        "askText" to mapOf("question" to "q", "text" to ""),
        "getDeviceInfo" to emptyMap(),
        "alarm" to mapOf("title" to "t", "body" to "b"),
        "mediaControl" to mapOf("action" to "play"),
        "setVolume" to mapOf("percent" to 50, "stream" to "media"),
        "setSoundMode" to mapOf("mode" to "silent"),
        "setDoNotDisturb" to mapOf("on" to true),
        "speak" to mapOf("text" to "t"),
        "openUrl" to mapOf("url" to "https://example.com"),
        "openApp" to mapOf("app" to "a"),
        "copyText" to mapOf("text" to "t"),
        "setBrightness" to mapOf("value" to "auto"),
        "setScreenTimeout" to mapOf("seconds" to 30),
        "getNowPlaying" to emptyMap(),
        "fetch" to mapOf("url" to "https://example.com", "opts" to JSONObject()),
        "runRoutine" to mapOf("routine" to "r")
    )

    private fun argumentsOf(name: String) = JSONObject(arguments.getValue(name))

    @Test fun everyFunctionHasTheExpectedGate() {
        assertEquals(gates, SCRIPT_FUNCTIONS.associate { it.name to if (it.gate is Gate.Free) free else it.gate })
    }

    @Test fun accessNamesItsFunctions() {
        fun names(access: Access) = functionsNeeding(access).toList()
        assertEquals(listOf("setSoundMode", "setDoNotDisturb"), names(Access.DO_NOT_DISTURB))
        assertEquals(listOf("setBrightness", "setScreenTimeout"), names(Access.SYSTEM_SETTINGS))
        assertEquals(listOf("getNowPlaying"), names(Access.READ_NOTIFICATIONS))
    }

    @Test fun onlyTheseFailTheRun() {
        assertEquals(
            setOf("speak", "ask", "askText", "storageSet", "getNowPlaying"),
            SCRIPT_FUNCTIONS.filter { it is Call && it.failsRun }.map { it.name }.toSet()
        )
    }

    @Test fun onlyTheseNeedAccess() {
        assertEquals(
            mapOf(
                "setSoundMode" to Access.DO_NOT_DISTURB,
                "setDoNotDisturb" to Access.DO_NOT_DISTURB,
                "setBrightness" to Access.SYSTEM_SETTINGS,
                "setScreenTimeout" to Access.SYSTEM_SETTINGS,
                "getNowPlaying" to Access.READ_NOTIFICATIONS
            ),
            SCRIPT_FUNCTIONS.mapNotNull { f -> f.access?.let { f.name to it } }.toMap()
        )
    }

    @Test fun namesAreUnique() {
        assertEquals(SCRIPT_FUNCTIONS.map { it.name }.distinct(), SCRIPT_FUNCTIONS.map { it.name })
    }

    private fun sent(kind: String) =
        Regex("__$kind\\('(\\w+)'").findAll(ScriptRunner.PREAMBLE_PREFIX).map { it.groupValues[1] }.toSet()

    @Test fun wrappersMatchTheDefinitions() {
        assertEquals(sent("send"), SCRIPT_FUNCTIONS.filterIsInstance<Command<*>>().map { it.name }.toSet())
        assertEquals(sent("call"), SCRIPT_FUNCTIONS.filterIsInstance<Call<*>>().map { it.name }.toSet())
    }

    @Test fun everyReaderTakesWhatItsWrapperSends() {
        val keys = Regex("__(?:call|send)\\('(\\w+)', \\{([^}]*)").findAll(ScriptRunner.PREAMBLE_PREFIX)
            .associate { match ->
                match.groupValues[1] to match.groupValues[2].split(',')
                    .map { it.substringBefore(':').trim() }.filter { it.isNotEmpty() }.toSet()
            }
        assertEquals(keys, arguments.mapValues { it.value.keys })
        SCRIPT_FUNCTIONS.forEach { function ->
            val args = Args(argumentsOf(function.name))
            function.read(args)
            args.finish()
        }
    }

    @Test fun gatedFunctionsNeverReachThePhone() {
        val reached = mutableListOf<String>()
        val phone = Proxy.newProxyInstance(Phone::class.java.classLoader, arrayOf(Phone::class.java)) { _, method, _ ->
            reached += method.name
            null
        } as Phone
        val run = RunContext(
            phone, Permissions(), null, CoroutineScope(Dispatchers.Unconfined), CompletableDeferred(), { reached += it }
        )
        val dispatcher = Dispatcher(SCRIPT_FUNCTIONS)
        val gated = SCRIPT_FUNCTIONS.filter { it.gate is Gate.Needs || it.gate == Gate.OwnScriptsOnly }
        assertEquals(17, gated.size)
        gated.forEach { function ->
            assertThrows(function.name, PermissionDeniedException::class.java) {
                if (function is Command) dispatcher.command(run, function.name, argumentsOf(function.name))
                else runBlocking { dispatcher.call(run, function.name, argumentsOf(function.name)) }
            }
        }
        assertEquals(emptyList<String>(), reached)
    }

    @Test fun waitingEndsWithTheScript() = runBlocking {
        var withdrawn = 0
        val unused = Proxy.newProxyInstance(Phone::class.java.classLoader, arrayOf(Phone::class.java)) { _, method, _ ->
            error("${method.name} wasn't expected")
        } as Phone
        val phone = object : Phone by unused {
            override suspend fun ask(question: String, text: String, buttons: List<String>): String? =
                try { awaitCancellation() } finally { withdrawn++ }

            override suspend fun askText(question: String, text: String): String? =
                try { awaitCancellation() } finally { withdrawn++ }
        }
        val ended = CompletableDeferred<Unit>()
        val run = RunContext(phone, null, null, this, ended, {})
        val dispatcher = Dispatcher(SCRIPT_FUNCTIONS)
        val ask = async { dispatcher.call(run, "ask", argumentsOf("ask")) }
        val askText = async { dispatcher.call(run, "askText", argumentsOf("askText")) }
        val sleep = async { dispatcher.call(run, "sleep", JSONObject().put("ms", 60_000)) }
        yield()
        ended.complete(Unit)
        withTimeout(5_000) {
            assertTrue(ask.await().isNull("answer"))
            assertTrue(askText.await().isNull("answer"))
            // Nothing is answered to a script that has ended
            sleep.join()
        }
        assertTrue(sleep.isCancelled)
        assertEquals(2, withdrawn)
    }

    // The app runs calls on several threads, so the question may start before anything else looks at whether
    // the script has ended. This dispatcher makes it start first every time.
    @Test fun nothingIsAskedOnceTheScriptHasEnded() = runBlocking(AtOnce) {
        val asked = mutableListOf<String>()
        val phone = Proxy.newProxyInstance(Phone::class.java.classLoader, arrayOf(Phone::class.java)) { _, method, _ ->
            asked += method.name
            null
        } as Phone
        val run = RunContext(phone, null, null, this, CompletableDeferred(Unit), {})
        val dispatcher = Dispatcher(SCRIPT_FUNCTIONS)
        assertTrue(dispatcher.call(run, "ask", argumentsOf("ask")).isNull("answer"))
        assertTrue(dispatcher.call(run, "askText", argumentsOf("askText")).isNull("answer"))
        assertEquals(emptyList<String>(), asked)
    }

    /** storageGet and storageSet are storage.get and storage.set to a script. */
    private fun scriptName(name: String) = name.replace(Regex("^storage([A-Z])")) { "storage." + it.value.last().lowercase() }

    @Test fun helpNamesEveryFunction() {
        val missing = SCRIPT_FUNCTIONS.map { scriptName(it.name) }
            .filterNot { name -> FUNCTIONS.any { "$name(" in it.code } }
        assertEquals("Not in ui/ScriptHelp.kt", emptyList<String>(), missing)
    }

    @Test fun formatDocNamesEveryFunction() {
        // Unit tests run in app/
        val file = File("../docs/automation-format.md")
        assertTrue("Can't find ${file.absolutePath}", file.isFile)
        val lines = file.readLines()
        val free = lines.firstOrNull { "need no permission" in it }.orEmpty()
        val missing = SCRIPT_FUNCTIONS.mapNotNull { function ->
            when (val gate = function.gate) {
                is Gate.Needs -> {
                    val row = lines.firstOrNull { it.startsWith("| `${gate.permission.key}` |") }.orEmpty()
                    "${function.name} in the ${gate.permission.key} row".takeUnless { "`${function.name}()`" in row }
                }
                // The line names storage once, for both of its functions
                is Gate.Free -> "${function.name} among those that need no permission"
                    .takeUnless { "`${scriptName(function.name).substringBefore('.')}`" in free }
                Gate.ByAddress, Gate.OwnScriptsOnly -> null
            }
        }
        assertEquals("Not in docs/automation-format.md", emptyList<String>(), missing)
    }
}
