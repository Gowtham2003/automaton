package com.gowthamg.automaton

import com.gowthamg.automaton.ui.SCRIPT_EXAMPLES
import com.gowthamg.automaton.script.Args
import com.gowthamg.automaton.script.Call
import com.gowthamg.automaton.script.Command
import com.gowthamg.automaton.script.Dispatcher
import com.gowthamg.automaton.script.Gate
import com.gowthamg.automaton.script.HttpStatusException
import com.gowthamg.automaton.script.retryDelayMs
import com.gowthamg.automaton.script.PREAMBLE_PREFIX
import com.gowthamg.automaton.script.LimitExceededException
import com.gowthamg.automaton.script.Phone
import com.gowthamg.automaton.script.RunContext
import com.gowthamg.automaton.script.SCRIPT_FUNCTIONS
import com.gowthamg.automaton.script.ScriptStorage
import com.gowthamg.automaton.script.functionsNeeding
import com.gowthamg.automaton.ui.FUNCTIONS
import java.io.File
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private object AtOnce : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
}

class FunctionsTest {

    /** A free function's reason is only for readers of the code. */
    private val free = Gate.Free("")

    private val gates = mapOf(
        "notify.toast" to free, "device.vibrate" to free, "device.setTorch" to free, "widget.set" to free,
        "time.sleep" to free, "storage.get" to free, "storage.set" to free, "storage.delete" to free, "storage.keys" to free,
        "base64.encode" to free, "base64.decode" to free,
        "crypto.hash" to free, "crypto.hmac" to free,
        "crypto.randomBytes" to free, "crypto.randomUUID" to free,
        "notify.show" to Gate.Needs(Permission.NOTIFY),
        "notify.remove" to Gate.Needs(Permission.NOTIFY),
        "calendar.events" to Gate.Needs(Permission.CALENDAR),
        "calendar.add" to Gate.Needs(Permission.CALENDAR_ADD),
        "ask.choice" to Gate.Needs(Permission.NOTIFY),
        "ask.text" to Gate.Needs(Permission.NOTIFY),
        "device.info" to Gate.Needs(Permission.DEVICE_INFO),
        "sound.getVolume" to Gate.Needs(Permission.DEVICE_INFO),
        "sound.getMode" to Gate.Needs(Permission.DEVICE_INFO),
        "sound.getDoNotDisturb" to Gate.Needs(Permission.DEVICE_INFO),
        "display.getBrightness" to Gate.Needs(Permission.DEVICE_INFO),
        "display.getTimeout" to Gate.Needs(Permission.DEVICE_INFO),
        "network.wifiName" to Gate.Needs(Permission.WIFI_NAME),
        "alarm.ring" to Gate.Needs(Permission.SOUND),
        "media.play" to Gate.Needs(Permission.SOUND),
        "media.pause" to Gate.Needs(Permission.SOUND),
        "media.next" to Gate.Needs(Permission.SOUND),
        "media.previous" to Gate.Needs(Permission.SOUND),
        "sound.setVolume" to Gate.Needs(Permission.SOUND),
        "sound.setMode" to Gate.Needs(Permission.SOUND),
        "sound.setDoNotDisturb" to Gate.Needs(Permission.SOUND),
        "speech.say" to Gate.Needs(Permission.SOUND),
        "apps.openUrl" to Gate.Needs(Permission.OPEN),
        "apps.open" to Gate.Needs(Permission.OPEN),
        "clipboard.copy" to Gate.Needs(Permission.CLIPBOARD),
        "display.setBrightness" to Gate.Needs(Permission.DISPLAY),
        "display.setTimeout" to Gate.Needs(Permission.DISPLAY),
        "media.nowPlaying" to Gate.Needs(Permission.NOW_PLAYING),
        "display.setWallpaper" to Gate.Needs(Permission.WALLPAPER),
        "http.request" to Gate.ByAddress,
        "routine.run" to Gate.OwnScriptsOnly
    )

    /** Every argument each wrapper sends, with a value that is accepted. */
    private val arguments: Map<String, Map<String, Any>> = mapOf(
        "notify.toast" to mapOf("text" to "m"),
        "device.vibrate" to mapOf("ms" to 1),
        "device.setTorch" to mapOf("on" to true),
        "widget.set" to mapOf("text" to "t"),
        "time.sleep" to mapOf("ms" to 1),
        "storage.get" to mapOf("key" to "k"),
        "storage.set" to mapOf("key" to "k", "value" to "v"),
        "storage.delete" to mapOf("key" to "k"),
        "storage.keys" to emptyMap(),
        "base64.encode" to mapOf("text" to "t", "urlSafe" to false),
        "base64.decode" to mapOf("data" to "dA=="),
        "crypto.hash" to mapOf("text" to "t", "algorithm" to "sha256", "encoding" to "hex"),
        "crypto.randomBytes" to mapOf("count" to 16, "encoding" to "hex"),
        "crypto.randomUUID" to emptyMap(),
        "crypto.hmac" to mapOf(
            "message" to "m", "key" to "k", "keyEncoding" to "text", "algorithm" to "sha256", "encoding" to "hex"
        ),
        "notify.show" to mapOf("title" to "t", "text" to "b", "id" to "i", "url" to "https://example.com"),
        "notify.remove" to mapOf("id" to "i"),
        "ask.choice" to mapOf("question" to "q", "buttons" to JSONArray(listOf("a")), "text" to ""),
        "ask.text" to mapOf("question" to "q", "text" to ""),
        "device.info" to emptyMap(),
        "sound.getVolume" to mapOf("stream" to "media"),
        "sound.getMode" to emptyMap(),
        "sound.getDoNotDisturb" to emptyMap(),
        "display.getBrightness" to emptyMap(),
        "display.getTimeout" to emptyMap(),
        "network.wifiName" to emptyMap(),
        "calendar.events" to mapOf("hours" to 24),
        "calendar.add" to mapOf(
            "title" to "t", "startTime" to 1, "endTime" to 2, "location" to "l", "text" to "b", "calendar" to "c",
            "allDay" to false
        ),
        "alarm.ring" to mapOf("title" to "t", "text" to "b"),
        "media.play" to emptyMap(),
        "media.pause" to emptyMap(),
        "media.next" to emptyMap(),
        "media.previous" to emptyMap(),
        "sound.setVolume" to mapOf("percent" to 50, "stream" to "media"),
        "sound.setMode" to mapOf("mode" to "silent"),
        "sound.setDoNotDisturb" to mapOf("on" to true),
        "speech.say" to mapOf("text" to "t"),
        "apps.openUrl" to mapOf("url" to "https://example.com"),
        "apps.open" to mapOf("name" to "a"),
        "clipboard.copy" to mapOf("text" to "t"),
        "display.setBrightness" to mapOf("percent" to "auto"),
        "display.setTimeout" to mapOf("seconds" to 30),
        "media.nowPlaying" to emptyMap(),
        "display.setWallpaper" to mapOf("url" to "https://example.com/a.jpg", "screen" to "both"),
        "http.request" to mapOf("url" to "https://example.com", "opts" to JSONObject()),
        "routine.run" to mapOf("routine" to "r")
    )

    private fun argumentsOf(name: String) = JSONObject(arguments.getValue(name))

    @Test fun everyFunctionHasTheExpectedGate() {
        assertEquals(gates, SCRIPT_FUNCTIONS.associate { it.name to if (it.gate is Gate.Free) free else it.gate })
    }

    @Test fun accessNamesItsFunctions() {
        fun names(access: Access) = functionsNeeding(access).toList()
        assertEquals(listOf("sound.setMode", "sound.setDoNotDisturb"), names(Access.DO_NOT_DISTURB))
        assertEquals(listOf("display.setBrightness", "display.setTimeout"), names(Access.SYSTEM_SETTINGS))
        assertEquals(listOf("media.nowPlaying"), names(Access.READ_NOTIFICATIONS))
        assertEquals(listOf("network.wifiName"), names(Access.WIFI_NAMES))
    }

    @Test fun onlyTheseNeedAccess() {
        assertEquals(
            mapOf(
                "sound.setMode" to Access.DO_NOT_DISTURB,
                "sound.setDoNotDisturb" to Access.DO_NOT_DISTURB,
                "display.setBrightness" to Access.SYSTEM_SETTINGS,
                "display.setTimeout" to Access.SYSTEM_SETTINGS,
                "media.nowPlaying" to Access.READ_NOTIFICATIONS,
                "network.wifiName" to Access.WIFI_NAMES,
                "calendar.events" to Access.CALENDAR,
                "calendar.add" to Access.CALENDAR_EDIT
            ),
            SCRIPT_FUNCTIONS.mapNotNull { f -> f.access?.let { f.name to it } }.toMap()
        )
    }

    @Test fun readersAnswerWithTheValue() = runBlocking {
        val unused = Proxy.newProxyInstance(Phone::class.java.classLoader, arrayOf(Phone::class.java)) { _, method, _ ->
            error("${method.name} wasn't expected")
        } as Phone
        val phone = object : Phone by unused {
            override fun getVolume(stream: String): Number = if (stream == "ring") 40 else 0
            override fun getSoundMode() = "vibrate"
            override fun getDoNotDisturb() = true
            override fun getBrightness(): Any = "auto"
            override fun getScreenTimeout() = 30
            override fun wifiName(): String? = null
        }
        suspend fun value(name: String, args: JSONObject = JSONObject()) =
            dispatcher.call(runOn(phone), name, args).opt("value")
        assertEquals(40, value("sound.getVolume", JSONObject().put("stream", "ring")))
        assertEquals("vibrate", value("sound.getMode"))
        assertEquals(true, value("sound.getDoNotDisturb"))
        assertEquals("auto", value("display.getBrightness"))
        assertEquals(30, value("display.getTimeout"))
        // Null or left out: the wrapper gives null for both
        assertTrue(dispatcher.call(runOn(phone), "network.wifiName", JSONObject()).isNull("value"))
    }

    @Test fun wallpaperScreensAreChecked() {
        val recorder = Recorder()
        val dispatcher = Dispatcher(SCRIPT_FUNCTIONS)
        fun set(screen: String) = runBlocking {
            dispatcher.call(runOn(recorder.phone), "display.setWallpaper", JSONObject().put("url", "u").put("screen", screen))
        }
        set("lock")
        assertThrows(IllegalArgumentException::class.java) { set("top") }
        assertEquals(listOf("setWallpaper|u|LOCK|null"), recorder.reached.map { it.removeSuffix("|") })
    }

    @Test fun namesAreUnique() {
        assertEquals(SCRIPT_FUNCTIONS.map { it.name }.distinct(), SCRIPT_FUNCTIONS.map { it.name })
    }

    @Test fun signingWithoutAKeySaysSo() {
        val args = JSONObject("{message: 'm', keyEncoding: 'text', algorithm: 'sha256', encoding: 'hex'}")
        val error = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { dispatcher.call(runOn(Recorder().phone), "crypto.hmac", args) }
        }
        assertEquals("\"key\" must be text", error.message)
    }

    @Test fun aUuidIsVersion4() = runBlocking {
        val value = dispatcher.call(runOn(Recorder().phone), "crypto.randomUUID", JSONObject()).getString("value")
        assertTrue(value, Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}").matches(value))
    }

    // A number would be turned into text as Kotlin writes it, not as the script does, and signed wrongly
    @Test fun onlyTextIsEncodedHashedAndSigned() {
        listOf(
            "base64.encode" to "text", "base64.decode" to "data", "crypto.hash" to "text",
            "crypto.hmac" to "message", "crypto.hmac" to "key"
        ).forEach { (name, key) ->
            listOf<Any>(1798800000.123, true).forEach { value ->
                val error = assertThrows("$name $key", IllegalArgumentException::class.java) {
                    runBlocking { dispatcher.call(runOn(Recorder().phone), name, argumentsOf(name).put(key, value)) }
                }
                assertEquals("\"$key\" must be text", error.message)
            }
        }
    }

    @Test fun whatIsEncodedHashedAndSignedCanBeAMillionCharacters() {
        listOf(
            "base64.encode" to "text", "base64.decode" to "data", "crypto.hash" to "text",
            "crypto.hmac" to "message", "crypto.hmac" to "key"
        ).forEach { (name, key) ->
            fun call(length: Int) = runBlocking {
                // Also valid Base64 at the limit, for decoding
                dispatcher.call(runOn(Recorder().phone), name, argumentsOf(name).put(key, "A".repeat(length)))
            }
            call(1_000_000)
            val error = assertThrows("$name $key", IllegalArgumentException::class.java) { call(1_000_001) }
            assertEquals("\"$key\" can be at most 1,000,000 characters", error.message)
        }
    }

    @Test fun wrappersMatchTheDefinitions() {
        val sent = Regex("__call\\(\\s*'([\\w.]+)'").findAll(PREAMBLE_PREFIX).map { it.groupValues[1] }.toSet()
        assertEquals(SCRIPT_FUNCTIONS.map { it.name }.toSet(), sent)
    }

    @Test fun everyReaderTakesWhatItsWrapperSends() {
        assertEquals(SCRIPT_FUNCTIONS.map { it.name }.toSet(), arguments.keys)
        SCRIPT_FUNCTIONS.forEach { function ->
            val args = Args(argumentsOf(function.name))
            function.read(args)
            args.finish()
        }
    }

    private fun show(run: RunContext, vararg options: Pair<String, String>) = dispatcher.command(
        run, "notify.show",
        JSONObject().put("title", "t").put("text", "b").also { json -> options.forEach { json.put(it.first, it.second) } }
    )

    @Test fun aNotificationsIdAndLinkReachThePhone() {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        show(run)
        show(run, "id" to "i", "url" to "geo:0,0?q=London")
        dispatcher.command(run, "notify.remove", JSONObject().put("id", "i"))
        assertEquals(listOf("notify|t|b|null|null", "notify|t|b|i|geo:0,0?q=London", "removeNotification|i"), recorder.reached)
    }

    @Test fun badNotificationIdsAndLinksAreRefused() {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        listOf("id" to "", "url" to "", "url" to "example.com", "url" to "file:///sdcard/a", "url" to "intent:#Intent;end")
            .forEach { option ->
                assertThrows(option.toString(), IllegalArgumentException::class.java) { show(run, option) }
            }
        assertThrows(IllegalArgumentException::class.java) {
            dispatcher.command(run, "notify.remove", JSONObject().put("id", ""))
        }
        assertEquals(
            "notify.show() can't open file: links",
            assertThrows(IllegalArgumentException::class.java) { show(run, "url" to "file:///a") }.message
        )
        assertEquals(emptyList<String>(), recorder.reached)
    }

    @Test fun aLinkInAPluginNeedsOpenToo() {
        val recorder = Recorder()
        fun run(vararg granted: Permission) = RunContext(
            recorder.phone, Permissions(granted = granted.toSet()), null, CoroutineScope(Dispatchers.Unconfined),
            CompletableDeferred(), {}
        )
        val link = "url" to "https://example.com"
        assertEquals(
            "notify.show() with \"url\" needs the \"open\" permission",
            assertThrows(PermissionDeniedException::class.java) { show(run(Permission.NOTIFY), link) }.message
        )
        assertThrows(PermissionDeniedException::class.java) { show(run(Permission.OPEN), link) }
        assertEquals(emptyList<String>(), recorder.reached)
        show(run(Permission.NOTIFY))
        show(run(Permission.NOTIFY, Permission.OPEN), link)
        assertEquals(listOf("notify|t|b|null|null", "notify|t|b|null|https://example.com"), recorder.reached)
    }

    @Test fun aVibrationOfNoTimeDoesNothing() {
        val recorder = Recorder()
        dispatcher.command(runOn(recorder.phone), "device.vibrate", JSONObject().put("ms", 0))
        assertEquals(emptyList<String>(), recorder.reached)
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
        assertEquals(30, gated.size)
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
        val ask = async { dispatcher.call(run, "ask.choice", argumentsOf("ask.choice")) }
        val askText = async { dispatcher.call(run, "ask.text", argumentsOf("ask.text")) }
        val sleep = async { dispatcher.call(run, "time.sleep", JSONObject().put("ms", 60_000)) }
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
        assertTrue(dispatcher.call(run, "ask.choice", argumentsOf("ask.choice")).isNull("answer"))
        assertTrue(dispatcher.call(run, "ask.text", argumentsOf("ask.text")).isNull("answer"))
        assertEquals(emptyList<String>(), asked)
    }

    /** A phone that records what reaches it, and the scope it was given to open things in. */
    private class Recorder {
        // Requests are logged from several threads
        val reached: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf<String>())
        val scopes = mutableListOf<CoroutineScope>()
        val phone = Proxy.newProxyInstance(Phone::class.java.classLoader, arrayOf(Phone::class.java)) { _, method, args ->
            scopes += args.orEmpty().filterIsInstance<CoroutineScope>()
            reached += (listOf(method.name) + args.orEmpty().filterNot { it is CoroutineScope || it is Continuation<*> })
                .joinToString("|")
            if (method.name == "showOnWidget") true else null
        } as Phone
    }

    private fun runOn(phone: Phone) = RunContext(
        phone, null, null, CoroutineScope(Dispatchers.Unconfined), CompletableDeferred(), {}
    )

    private val dispatcher = Dispatcher(SCRIPT_FUNCTIONS)

    private fun limitReached(message: String, action: () -> Unit) =
        assertEquals(message, assertThrows(LimitExceededException::class.java) { action() }.message)

    @Test fun theLimitIsPerRunAndPerGroup() {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        fun open(name: String) = dispatcher.command(run, name, argumentsOf(name))
        // Only calls with readable arguments count
        assertThrows(IllegalArgumentException::class.java) { dispatcher.command(run, "apps.open", JSONObject()) }
        open("apps.openUrl")
        open("apps.open")
        open("apps.openUrl")
        limitReached("apps.open() can be used 3 times in a run") { open("apps.open") }
        limitReached("apps.openUrl() can be used 3 times in a run") { open("apps.openUrl") }
        assertEquals(3, recorder.reached.size)
        // Another group, and another run
        dispatcher.command(run, "notify.show", argumentsOf("notify.show"))
        dispatcher.command(runOn(recorder.phone), "apps.open", argumentsOf("apps.open"))
        assertEquals(5, recorder.reached.size)
    }

    @Test fun eachCountedFunctionStopsAtItsLimit() {
        val limits = mapOf("notify.show" to 20, "alarm.ring" to 3, "routine.run" to 10, "notify.toast" to 50, "apps.openUrl" to 3)
        limits.forEach { (name, max) ->
            val recorder = Recorder()
            val run = runOn(recorder.phone)
            repeat(max) { dispatcher.command(run, name, argumentsOf(name)) }
            limitReached("$name() can be used $max times in a run") {
                dispatcher.command(run, name, argumentsOf(name))
            }
            assertEquals(name, max, recorder.reached.size)
        }
    }

    @Test fun twentyQuestionsARunCountingBothKinds() = runBlocking {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        suspend fun ask(name: String) = dispatcher.call(run, name, argumentsOf(name))
        repeat(10) { ask("ask.choice"); ask("ask.text") }
        listOf("ask.choice", "ask.text").forEach { name ->
            limitReached("$name() can be used 20 times in a run") { runBlocking { ask(name) } }
        }
        assertEquals(20, recorder.reached.size)
        // Questions don't count as notifications
        dispatcher.command(run, "notify.show", argumentsOf("notify.show"))
        assertEquals(21, recorder.reached.size)
    }

    @Test fun cuttingNeverSplitsAnEmoji() {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        val emoji = "\uD83D\uDE00"
        val toast = "x".repeat(499)
        val text = "x".repeat(4_999)
        dispatcher.command(run, "notify.toast", JSONObject().put("text", toast + emoji))
        dispatcher.command(run, "notify.show", JSONObject().put("title", text + emoji).put("text", text.drop(1) + emoji))
        runBlocking {
            dispatcher.call(
                run, "ask.choice",
                JSONObject().put("question", text + emoji).put("text", "")
                    .put("buttons", JSONArray(listOf(text + emoji)))
            )
        }
        // One that just fits stays whole
        assertEquals(
            listOf("toast|$toast", "notify|$text|${text.drop(1)}$emoji|null|null", "ask|$text||[$text]"),
            recorder.reached
        )
    }

    @Test fun longTextIsCutAndLongAddressesRefused() {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        val long = "x".repeat(100_001)
        fun send(name: String, vararg args: Pair<String, Any>) = dispatcher.command(run, name, JSONObject(args.toMap()))

        send("notify.toast", "text" to long)
        send("notify.show", "title" to long, "text" to long)
        send("alarm.ring", "title" to long, "text" to long)
        val text = "x".repeat(5_000)
        assertEquals(listOf("toast|${"x".repeat(500)}", "notify|$text|$text|null|null", "alarm|$text|$text"), recorder.reached)

        recorder.reached.clear()
        val question = JSONObject().put("question", long).put("text", long)
        runBlocking {
            dispatcher.call(run, "ask.text", question)
            dispatcher.call(run, "ask.choice", question.put("buttons", JSONArray(listOf(long))))
        }
        assertEquals(listOf("askText|$text|$text", "ask|$text|$text|[$text]"), recorder.reached)

        recorder.reached.clear()
        for ((name, key) in listOf("apps.openUrl" to "url", "clipboard.copy" to "text")) {
            val refused = assertThrows(IllegalArgumentException::class.java) { send(name, key to long) }
            assertEquals("\"$key\" can be at most 100,000 characters", refused.message)
        }
        assertEquals(emptyList<String>(), recorder.reached)
        send("apps.openUrl", "url" to long.dropLast(1))
        send("clipboard.copy", "text" to long.dropLast(1))
        assertEquals(listOf("openUrl|${long.dropLast(1)}", "copyText|${long.dropLast(1)}"), recorder.reached)
    }

    @Test fun vibrationIsCut() {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        listOf(60_000L, 10_000L, 300L, -1L).forEach { dispatcher.command(run, "device.vibrate", JSONObject().put("ms", it)) }
        // A negative time is passed on, for Android to refuse
        assertEquals(listOf("vibrate|10000", "vibrate|10000", "vibrate|300", "vibrate|-1"), recorder.reached)
    }

    @Test fun opensJoinTheRun() {
        val recorder = Recorder()
        val run = runOn(recorder.phone)
        dispatcher.command(run, "apps.openUrl", argumentsOf("apps.openUrl"))
        dispatcher.command(run, "apps.open", argumentsOf("apps.open"))
        assertEquals(listOf(run.scope, run.scope), recorder.scopes)
    }

    @Test fun fiveHundredFetchesARun() = runBlocking {
        val run = runOn(Recorder().phone)
        // Not an address, so nothing is sent. Many at once, so the count has to hold across threads
        val args = JSONObject().put("url", "nowhere").put("opts", JSONObject())
        val failures = List(600) {
            async(Dispatchers.Default) { runCatching { dispatcher.call(run, "http.request", args) }.exceptionOrNull() }
        }.awaitAll()
        val refused = failures.filterIsInstance<LimitExceededException>()
        assertEquals(100, refused.size)
        assertEquals("http.request() can be used 500 times in a run", refused.first().message)
    }

    @Test fun sixFetchesAtOnceAndTheRestWait() = runBlocking {
        val server = ServerSocket(0, 20, InetAddress.getLoopbackAddress())
        server.soTimeout = 10_000
        try {
            val run = runOn(Recorder().phone)
            val args = JSONObject().put("url", "http://127.0.0.1:${server.localPort}/").put("opts", JSONObject())
            val answers = List(10) { async(Dispatchers.IO) { dispatcher.call(run, "http.request", args) } }
            withContext(Dispatchers.IO) {
                fun answer(socket: Socket) = socket.use {
                    val request = it.getInputStream().bufferedReader()
                    while (!request.readLine().isNullOrEmpty()) Unit
                    it.getOutputStream().write(
                        "HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
                    )
                }
                val first = List(6) { server.accept() }
                // The seventh waits its turn
                server.soTimeout = 1_000
                assertThrows(SocketTimeoutException::class.java) { server.accept() }
                server.soTimeout = 10_000
                first.forEach(::answer)
                repeat(4) { answer(server.accept()) }
            }
            assertEquals(List(10) { 200 }, answers.awaitAll().map { it.getInt("status") })
        } finally {
            server.close()
        }
    }

    @Test fun storageGivesBackWhatItHoldsAndForgetsWhatIsDeleted() = runBlocking {
        val values = mutableMapOf("k" to "plain text")
        val storage = object : ScriptStorage {
            override suspend fun get(key: String) = values[key]
            override suspend fun set(key: String, value: String) { values[key] = value }
            override suspend fun delete(key: String) { values.remove(key) }
            override suspend fun keys() = values.keys.sorted()
        }
        val run = RunContext(
            Recorder().phone, null, storage, CoroutineScope(Dispatchers.Unconfined), CompletableDeferred(), {}
        )
        val key = JSONObject().put("key", "k")
        assertEquals("plain text", dispatcher.call(run, "storage.get", key).getString("value"))
        dispatcher.call(run, "storage.delete", JSONObject().put("key", "k"))
        assertTrue(values.isEmpty())
        values["b"] = "2"
        values["a"] = "1"
        assertEquals("""["a","b"]""", dispatcher.call(run, "storage.keys", JSONObject()).getJSONArray("keys").toString())
    }

    /** Answers every request with [head], and counts them. */
    private fun server(head: String, block: (url: String, requests: () -> Int) -> Unit) {
        ServerSocket(0, 10, InetAddress.getLoopbackAddress()).use { server ->
            val requests = java.util.concurrent.atomic.AtomicInteger()
            kotlin.concurrent.thread(isDaemon = true) {
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    socket.use {
                        val reader = it.getInputStream().bufferedReader()
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        requests.incrementAndGet()
                        it.getOutputStream().write(
                            "HTTP/1.1 $head\r\nContent-Length: 2\r\nConnection: close\r\n\r\nhi".toByteArray()
                        )
                    }
                }
            }
            block("http://127.0.0.1:${server.localPort}/", requests::get)
        }
    }

    /** An address that nothing listens on. */
    private fun silent() = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { "http://127.0.0.1:${it.localPort}/" }

    private fun request(run: RunContext, url: String, options: String = "{}") = runBlocking {
        dispatcher.call(run, "http.request", JSONObject().put("url", url).put("opts", JSONObject(options)))
    }

    private fun <T> withoutDelay(block: () -> T): T {
        retryDelayMs = 0
        return try { block() } finally { retryDelayMs = 10_000 }
    }

    @Test fun aFailedAnswerIsAnErrorUnlessAskedFor() = server("404 X") { url, _ ->
        val run = runOn(Recorder().phone)
        val error = assertThrows(HttpStatusException::class.java) { request(run, url) }
        assertEquals("The server answered 404", error.message)
        assertEquals(404, error.response.getInt("status"))
        assertEquals("hi", error.response.getString("body"))
        assertEquals(404, request(run, url, "{throwOnError: false}").getInt("status"))
    }

    @Test fun aRedirectLeftToTheScriptIsNoError() = server("302 X\r\nLocation: /next\r\nX-Two: a\r\nX-Two: b") { url, _ ->
        val answer = request(runOn(Recorder().phone), url, "{redirect: 'manual'}")
        assertEquals(302, answer.getInt("status"))
        assertEquals("/next", answer.getJSONObject("headers").getString("location"))
        assertEquals("a, b", answer.getJSONObject("headers").getString("x-two"))
    }

    @Test fun onlyARequestWithoutAnAnswerIsTriedAgain() = withoutDelay {
        val recorder = Recorder()
        assertThrows(java.io.IOException::class.java) { request(runOn(recorder.phone), silent(), "{attempts: 3}") }
        assertEquals(3, recorder.reached.count { it.startsWith("logRequest") })
        server("500 X") { url, requests ->
            assertThrows(HttpStatusException::class.java) { request(runOn(recorder.phone), url, "{attempts: 3}") }
            assertEquals(1, requests())
        }
    }

    @Test fun aRedirectThatFailsIsNotSentAgain() = withoutDelay {
        server("302 X\r\nLocation: ${silent()}") { url, requests ->
            assertThrows(IllegalStateException::class.java) { request(runOn(Recorder().phone), url, "{attempts: 3}") }
            assertEquals(1, requests())
        }
    }

    @Test fun jsonIsSentAsTheBody() {
        val sent = java.util.concurrent.atomic.AtomicReference<String>()
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            kotlin.concurrent.thread(isDaemon = true) {
                server.accept().use {
                    val reader = it.getInputStream().bufferedReader()
                    val head = generateSequence { reader.readLine() }.takeWhile { line -> line.isNotEmpty() }.toList()
                    val body = CharArray(7).also { chars -> var n = 0
                        while (n < 7) n += reader.read(chars, n, 7 - n)
                    }
                    sent.set(head.single { line -> line.startsWith("Content-Type", true) } + " " + String(body))
                    it.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                }
            }
            request(runOn(Recorder().phone), "http://127.0.0.1:${server.localPort}/", "{method: 'POST', json: {a: 1}}")
        }
        assertEquals("Content-Type: application/json {\"a\":1}", sent.get())
    }

    @Test fun eachAttemptCountsAsARequest() = withoutDelay {
        val run = runOn(Recorder().phone)
        val url = silent()
        repeat(100) { assertThrows(java.io.IOException::class.java) { request(run, url, "{attempts: 5}") } }
        limitReached("http.request() can be used 500 times in a run") { request(run, url) }
    }

    @Test fun badOptionsAreRefused() {
        val run = runOn(Recorder().phone)
        for ((options, message) in listOf(
            "{attempts: 6}" to "\"attempts\" must be from 1 to 5",
            "{attempts: 0}" to "\"attempts\" must be from 1 to 5",
            "{timeout: 5}" to "Unknown option: \"timeout\"",
            "{body: 'a', json: 1}" to "Use \"body\" or \"json\", not both",
            "{throwOnError: 'no'}" to "\"throwOnError\" must be true or false"
        )) {
            val error = assertThrows(IllegalArgumentException::class.java) { request(run, "nowhere", options) }
            assertEquals(message, error.message)
        }
    }

    @Test fun theTypesDeclareEveryFunctionAndTriggerType() {
        val types = File("../docs/atm.d.ts").readText()
        val format = File("../docs/automation-format.md").readText()
        SCRIPT_FUNCTIONS.forEach { function ->
            val (area, verb) = function.name.split(".")
            val block = types.substringAfter("namespace $area {", "").substringBefore("\n    }")
            assertTrue("${function.name} in atm.d.ts", Regex("function $verb[(<]| as $verb\\b").containsMatchIn(block))
            assertTrue("${function.name} in the format doc", "${function.name}" in format)
        }
        (TRIGGER_TYPES.map { it.scriptType } + "routine").forEach { assertTrue(it, "\"$it\"" in types) }
    }

    @Test fun theTypesDeclareNoFunctionByAReservedWord() {
        val types = File("../docs/atm.d.ts").readText()
        assertEquals(null, Regex("function (delete|new|default|export|import|in|do|if|for)\\b").find(types)?.value)
    }

    @Test fun noExampleUsesARemovedName() {
        val removed = Regex(
            "(?<![.\\w])(fetch|notify|alarm|toast|speak|ask|askText|sleep|torch|vibrate|setVolume|setSoundMode|" +
                "showOnWidget|copyText|getDeviceInfo)\\s*\\(|(?<!atm\\.)context\\b\\.|= context;|(?<!atm\\.)\\bstorage\\."
        )
        SCRIPT_EXAMPLES.forEach { assertEquals(it.title, null, removed.find(it.code)?.value) }
    }

    @Test fun helpNamesEveryFunction() {
        val missing = SCRIPT_FUNCTIONS.map { it.name }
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
                    .takeUnless { "`${if (function.name.startsWith("storage.")) "storage" else function.name}`" in free }
                Gate.ByAddress, Gate.OwnScriptsOnly -> null
            }
        }
        assertEquals("Not in docs/automation-format.md", emptyList<String>(), missing)
    }
}
