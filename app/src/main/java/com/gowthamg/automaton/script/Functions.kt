package com.gowthamg.automaton.script

import com.gowthamg.automaton.Access
import com.gowthamg.automaton.Permission
import com.gowthamg.automaton.WallpaperScreen
import com.gowthamg.automaton.cancellableFetch
import com.gowthamg.automaton.cutTo
import com.gowthamg.automaton.questionButtons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

// Every function scripts can use. Each wrapper in ScriptRunner's preamble has its definition here,
// which must read every argument the wrapper sends.

private val NOTIFY = Gate.Needs(Permission.NOTIFY)
private val SOUND = Gate.Needs(Permission.SOUND)
private val OPEN = Gate.Needs(Permission.OPEN)
private val DISPLAY = Gate.Needs(Permission.DISPLAY)
private val WALLPAPER = Gate.Needs(Permission.WALLPAPER)

// What one run may do, so that a mistake or a hostile script can't flood the phone
private val NOTIFICATIONS = Limit("notify", 20)
private val TOASTS = Limit("toast", 50)
private val ALARMS = Limit("alarm", 3)
private val OPENS = Limit("open", 3)
private val ROUTINE_RUNS = Limit("runRoutine", 10)
private val FETCHES = Limit("fetch", 500)
private val QUESTIONS = Limit("ask", 20)
private val WALLPAPERS = Limit("setWallpaper", 3)

private const val MAX_TOAST = 500
/** Of a notification, an alarm or a question. */
private const val MAX_TEXT = 5_000
/** Of an address to open or a text to copy, which would be wrong if cut. */
private const val MAX_WHOLE = 100_000
private const val MAX_VIBRATION_MS = 10_000L

private fun Args.cut(key: String) = text(key).cutTo(MAX_TEXT)

private val COMMANDS: List<Command<*>> = listOf(
    command("toast", Gate.Free("A passing message on screen"), { text("msg").cutTo(MAX_TOAST) }, limit = TOASTS) {
        phone.toast(it)
    },
    command("vibrate", Gate.Free("Easy to notice, and over by itself"), { minOf(long("ms"), MAX_VIBRATION_MS) }) {
        phone.vibrate(it)
    },
    command("torch", Gate.Free("Easy to notice and to turn off"), { flag("on") }) { phone.torch(it) },
    command("showOnWidget", Gate.Free("Only the routine's own widget"), { text("text") }) {
        if (!phone.showOnWidget(it)) output("On the widget: $it")
    },
    command("notify", NOTIFY, { cut("title") to cut("body") }, limit = NOTIFICATIONS) { (title, body) ->
        phone.notify(title, body)
    },
    command("alarm", SOUND, { cut("title") to cut("body") }, limit = ALARMS) { (title, body) ->
        phone.alarm(title, body)
    },
    command("mediaControl", SOUND, { text("action") }) { phone.mediaControl(it) },
    // -1, which is refused, if the script passed something that isn't a number
    command("setVolume", SOUND, { intOr("percent", -1) to text("stream") }) { (percent, stream) ->
        phone.setVolume(percent, stream)
    },
    command("setSoundMode", SOUND, { text("mode") }, Access.DO_NOT_DISTURB) { phone.setSoundMode(it) },
    command("setDoNotDisturb", SOUND, { flag("on") }, Access.DO_NOT_DISTURB) { phone.setDoNotDisturb(it) },
    // These two check the value themselves
    command("setBrightness", DISPLAY, { value("value") }, Access.SYSTEM_SETTINGS) { phone.setBrightness(it) },
    command("setScreenTimeout", DISPLAY, { value("seconds") }, Access.SYSTEM_SETTINGS) { phone.setScreenTimeout(it) },
    command("copyText", Gate.Needs(Permission.CLIPBOARD), { textUpTo("text", MAX_WHOLE) }) { phone.copyText(it) },
    command("openUrl", OPEN, { textUpTo("url", MAX_WHOLE) }, limit = OPENS) { phone.openUrl(it, scope) },
    command("openApp", OPEN, { text("app") }, limit = OPENS) { phone.openApp(it, scope) },
    // No permission allows this: the other routine may not be restricted
    command("runRoutine", Gate.OwnScriptsOnly, { text("routine") }, limit = ROUTINE_RUNS) { phone.runRoutine(it) }
)

private val CALLS: List<Call<*>> = listOf(
    call("fetch", Gate.ByAddress, { anyText("url") to objectOrNull("opts") }, limit = FETCHES) { (url, opts) ->
        // The time a request may take starts when it does
        fetches.withPermit { cancellableFetch(url, opts, permissions, onAnswer = phone::logRequest) }
    },
    call("getDeviceInfo", Gate.Needs(Permission.DEVICE_INFO), {}) { phone.deviceInfo() },
    call("sleep", Gate.Free("Only waits"), { long("ms") }) { ms ->
        // Nothing is left to wait for once the script has ended, such as after losing a Promise.race
        if (withTimeoutOrNull(ms) { ended.await() } != null) throw CancellationException()
        JSONObject()
    },
    call("speak", SOUND, { text("text") }, failsRun = true) {
        phone.speak(it)
        JSONObject()
    },
    call("ask", NOTIFY, {
        val buttons = questionButtons(array("buttons")).map { it.cutTo(MAX_TEXT) }
        Triple(cut("question"), cut("text"), buttons)
    }, failsRun = true, limit = QUESTIONS) { (question, text, buttons) ->
        answer(untilEnded { phone.ask(question, text, buttons) })
    },
    call(
        "askText", NOTIFY, { cut("question") to cut("text") }, failsRun = true, limit = QUESTIONS
    ) { (question, text) ->
        answer(untilEnded { phone.askText(question, text) })
    },
    call(
        "setWallpaper", WALLPAPER, { textUpTo("url", MAX_WHOLE) to wallpaperScreen(text("screen")) },
        failsRun = true, limit = WALLPAPERS
    ) { (url, screen) ->
        // Each address the picture comes from is checked like one for fetch
        phone.setWallpaper(url, screen, permissions)
        JSONObject()
    },
    call(
        "getNowPlaying", Gate.Needs(Permission.NOW_PLAYING), {}, failsRun = true, access = Access.READ_NOTIFICATIONS
    ) {
        JSONObject().put("nowPlaying", phone.nowPlaying() ?: JSONObject.NULL)
    },
    call("storageGet", Gate.Free("Only the routine's own storage"), { anyText("key") }) { key ->
        JSONObject().put("value", storage?.get(key))
    },
    call(
        "storageSet", Gate.Free("Only the routine's own storage"), { anyText("key") to text("value") },
        failsRun = true
    ) { (key, value) ->
        storage?.set(key, value)
        JSONObject()
    }
)

val SCRIPT_FUNCTIONS: List<ScriptFunction<*>> = COMMANDS + CALLS

/** The names of the functions that only work once the user has allowed [access]. */
fun functionsNeeding(access: Access): Array<String> =
    SCRIPT_FUNCTIONS.filter { it.access == access }.map { it.name }.toTypedArray()

private fun <A> command(
    name: String,
    gate: Gate,
    read: Args.() -> A,
    access: Access? = null,
    limit: Limit? = null,
    perform: RunContext.(A) -> Unit
): Command<A> = object : Command<A>(name, gate, access, limit) {
    override fun read(args: Args) = args.read()
    override fun perform(run: RunContext, args: A) = run.perform(args)
}

private fun <A> call(
    name: String,
    gate: Gate,
    read: Args.() -> A,
    failsRun: Boolean = false,
    access: Access? = null,
    limit: Limit? = null,
    answer: suspend RunContext.(A) -> JSONObject
): Call<A> = object : Call<A>(name, gate, access, limit) {
    override val failsRun = failsRun
    override fun read(args: Args) = args.read()
    override suspend fun answer(run: RunContext, args: A) = run.answer(args)
}

private fun wallpaperScreen(name: String) =
    requireNotNull(WallpaperScreen.entries.firstOrNull { it.name.lowercase() == name }) {
        "setWallpaper() takes \"home\", \"lock\" or \"both\""
    }

private fun answer(text: String?) = JSONObject().put("answer", text ?: JSONObject.NULL)

/** Withdraws the question if the script ends without waiting for the answer. */
private suspend fun RunContext.untilEnded(ask: suspend () -> String?): String? = coroutineScope {
    // A question that wasn't waited for must not show up after the script
    if (ended.isCompleted) return@coroutineScope null
    val answer = async { ask() }
    select {
        answer.onAwait { it }
        ended.onAwait { answer.cancel(); null }
    }
}
