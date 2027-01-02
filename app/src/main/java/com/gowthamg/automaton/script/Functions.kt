package com.gowthamg.automaton.script

import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.MediaCommand
import com.gowthamg.automaton.model.NewEvent
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.PermissionDeniedException
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.model.contains
import com.gowthamg.automaton.model.cutTo
import com.gowthamg.automaton.model.linkScheme
import com.gowthamg.automaton.net.cancellableFetch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

// Every function scripts can use, by its name after "atm.". Each wrapper in Preamble.kt has its definition here,
// which must read every argument the wrapper sends.
private val NOTIFY = Gate.Needs(Permission.NOTIFY)
private val SOUND = Gate.Needs(Permission.SOUND)
private val OPEN = Gate.Needs(Permission.OPEN)
private val DISPLAY = Gate.Needs(Permission.DISPLAY)
private val WALLPAPER = Gate.Needs(Permission.WALLPAPER)
private val DEVICE_INFO = Gate.Needs(Permission.DEVICE_INFO)

// What one run may do, so that a mistake or a hostile script can't flood the phone
private val NOTIFICATIONS = Limit("notify", 20)
private val TOASTS = Limit("toast", 50)
private val ALARMS = Limit("alarm", 3)
private val OPENS = Limit("open", 3)
private val ROUTINE_RUNS = Limit("runRoutine", 10)
private val FETCHES = Limit("fetch", 500)
private val QUESTIONS = Limit("ask", 20)
private val WALLPAPERS = Limit("setWallpaper", 3)
private val EVENTS = Limit("addEvent", 5)

private const val MAX_TOAST = 500
/** Of a notification, an alarm or a question. */
private const val MAX_TEXT = 5_000
/** Of an address to open or a text to copy, which would be wrong if cut. */
private const val MAX_WHOLE = 100_000
private const val MAX_VIBRATION_MS = 10_000L
/** Of what is encoded, hashed or signed, which would be wrong if cut. */
private const val MAX_INPUT = 1_000_000

private val COMPUTES = Gate.Free("Only computes")

private fun Args.input(key: String) = stringUpTo(key, MAX_INPUT)

private class Signing(
    val message: String, val key: String, val keyEncoding: String, val algorithm: String, val encoding: String
)

private fun Args.signing() =
    Signing(input("message"), input("key"), text("keyEncoding"), text("algorithm"), text("encoding"))

private fun Args.cut(key: String) = text(key).cutTo(MAX_TEXT)

private class Notice(val title: String, val body: String, val id: String?, val url: String?)

private fun Args.notification() = Notice(
    cut("title"), cut("text"),
    id = if (value("id") == null) null else notificationId(),
    url = if (value("url") == null) null else textUpTo("url", MAX_WHOLE).also { linkScheme(it, "notify.show") }
)

// Refused rather than cut, which could make two IDs the same
private fun Args.notificationId() = textUpTo("id", MAX_TEXT).also { require(it.isNotEmpty()) { "\"id\" can't be empty" } }

private const val MAX_HOURS = 31 * 24

private fun Args.hours(): Int {
    val hours = (value("hours") ?: return 24) as? Number
    require(hours != null && hours.toDouble() >= 1 && hours.toDouble() <= MAX_HOURS) {
        "\"hours\" must be a number from 1 to $MAX_HOURS"
    }
    return hours.toInt()
}

// Only a number: a Date arrives as text, and guessing what text means could put an event on the wrong day
private fun Args.time(key: String): Long =
    requireNotNull(value(key) as? Number) { "\"$key\" must be a number of milliseconds, as date.getTime() gives" }.toLong()

internal fun Args.newEvent(): NewEvent {
    fun optional(key: String) = if (value(key) == null) "" else cut(key)
    val title = cut("title").also { require(it.isNotBlank()) { "\"title\" can't be empty" } }
    val start = time("startTime")
    val end = if (value("endTime") == null) null else time("endTime")
    require(end == null || end >= start) { "\"endTime\" is before \"startTime\"" }
    return NewEvent(
        title, start, end,
        location = optional("location"),
        text = optional("text"),
        calendar = optional("calendar").ifEmpty { null },
        allDay = value("allDay") != null && flag("allDay")
    )
}

private val COMMANDS: List<Command<*>> = listOf(
    command("notify.toast", Gate.Free("A passing message on screen"), { text("text").cutTo(MAX_TOAST) }, limit = TOASTS) {
        phone.toast(it)
    },
    command("device.vibrate", Gate.Free("Easy to notice, and over by itself"), { minOf(long("ms"), MAX_VIBRATION_MS) }) {
        if (it != 0L) phone.vibrate(it)
    },
    command("device.setTorch", Gate.Free("Easy to notice and to turn off"), { flag("on") }) { phone.torch(it) },
    command("widget.set", Gate.Free("Only the routine's own widget"), { text("text") }) {
        if (!phone.showOnWidget(it)) output("On the widget: $it")
    },
    command("notify.show", NOTIFY, { notification() }, limit = NOTIFICATIONS) {
        // Tapping it opens the link, so it takes what apps.openUrl() does
        if (it.url != null && permissions != null && Permission.OPEN !in permissions) {
            throw PermissionDeniedException("notify.show() with \"url\" needs the \"open\" permission")
        }
        phone.notify(it.title, it.body, it.id, it.url)
    },
    command("notify.remove", NOTIFY, { notificationId() }) { phone.removeNotification(it) },
    command("alarm.ring", SOUND, { cut("title") to cut("text") }, limit = ALARMS) { (title, body) ->
        phone.alarm(title, body)
    },
    // -1, which is refused, if the script passed something that isn't a number
    command("sound.setVolume", SOUND, { numberOr("percent", -1.0) to text("stream") }) { (percent, stream) ->
        phone.setVolume(percent, stream)
    },
    command("sound.setMode", SOUND, { text("mode") }, Access.DO_NOT_DISTURB) { phone.setSoundMode(it) },
    command("sound.setDoNotDisturb", SOUND, { flag("on") }, Access.DO_NOT_DISTURB) { phone.setDoNotDisturb(it) },
    // These two check the value themselves
    command("display.setBrightness", DISPLAY, { value("percent") }, Access.SYSTEM_SETTINGS) { phone.setBrightness(it) },
    command("display.setTimeout", DISPLAY, { value("seconds") }, Access.SYSTEM_SETTINGS) { phone.setScreenTimeout(it) },
    command("clipboard.copy", Gate.Needs(Permission.CLIPBOARD), { textUpTo("text", MAX_WHOLE) }) { phone.copyText(it) },
    command("apps.openUrl", OPEN, { textUpTo("url", MAX_WHOLE) }, Access.DISPLAY_OVER_APPS, OPENS) { phone.openUrl(it, scope) },
    command("apps.open", OPEN, { text("name") }, Access.DISPLAY_OVER_APPS, OPENS) { phone.openApp(it, scope) },
    // No permission allows this: the other routine may not be restricted
    command("routine.run", Gate.OwnScriptsOnly, { text("routine") }, limit = ROUTINE_RUNS) { phone.runRoutine(it) }
) + MediaCommand.entries.map { media ->
    val action = media.name.lowercase()
    command("media.$action", SOUND, {}) { phone.mediaControl(action) }
}

private val CALLS: List<Call<*>> = listOf(
    call("http.request", Gate.ByAddress, { anyText("url") to objectOrNull("opts") }, limit = FETCHES) { (url, opts) ->
        send(url, RequestOptions(opts))
    },
    call("device.info", DEVICE_INFO, {}) { phone.deviceInfo() },
    call("sound.getVolume", DEVICE_INFO, { text("stream") }) { value(phone.getVolume(it)) },
    call("sound.getMode", DEVICE_INFO, {}) { value(phone.getSoundMode()) },
    call("sound.getDoNotDisturb", DEVICE_INFO, {}) { value(phone.getDoNotDisturb()) },
    call("display.getBrightness", DEVICE_INFO, {}) { value(phone.getBrightness()) },
    call("display.getTimeout", DEVICE_INFO, {}) { value(phone.getScreenTimeout()) },
    call("network.wifiName", Gate.Needs(Permission.WIFI_NAME), {}, access = Access.WIFI_NAMES) {
        value(phone.wifiName())
    },
    call("calendar.events", Gate.Needs(Permission.CALENDAR), { hours() }, access = Access.CALENDAR) {
        JSONObject().put("events", phone.calendarEvents(it))
    },
    call(
        "calendar.add", Gate.Needs(Permission.CALENDAR_ADD), { newEvent() }, access = Access.CALENDAR_EDIT,
        limit = EVENTS
    ) {
        phone.addEvent(it)
        JSONObject()
    },
    call("time.sleep", Gate.Free("Only waits"), { long("ms") }) { ms ->
        // Nothing is left to wait for once the script has ended, after an error nobody caught or a stopped run
        if (withTimeoutOrNull(ms) { ended.await() } != null) throw CancellationException()
        JSONObject()
    },
    call("speech.say", SOUND, { text("text") }) {
        phone.speak(it)
        JSONObject()
    },
    call("ask.choice", NOTIFY, {
        val buttons = questionButtons(array("buttons")).map { it.cutTo(MAX_TEXT) }
        Triple(cut("question"), cut("text"), buttons)
    }, limit = QUESTIONS) { (question, text, buttons) ->
        answer(untilEnded { phone.ask(question, text, buttons) })
    },
    call(
        "ask.text", NOTIFY, { cut("question") to cut("text") }, limit = QUESTIONS
    ) { (question, text) ->
        answer(untilEnded { phone.askText(question, text) })
    },
    call(
        "display.setWallpaper", WALLPAPER, { textUpTo("url", MAX_WHOLE) to wallpaperScreen(text("screen")) },
        limit = WALLPAPERS
    ) { (url, screen) ->
        // Each address the picture comes from is checked like one for fetch
        phone.setWallpaper(url, screen, permissions)
        JSONObject()
    },
    call(
        "media.nowPlaying", Gate.Needs(Permission.NOW_PLAYING), {}, access = Access.READ_NOTIFICATIONS
    ) {
        JSONObject().put("nowPlaying", phone.nowPlaying() ?: JSONObject.NULL)
    },
    call("storage.get", Gate.Free("Only the routine's own storage"), { anyText("key") }) { key ->
        JSONObject().put("value", storage?.get(key))
    },
    call(
        "storage.set", Gate.Free("Only the routine's own storage"), { anyText("key") to json("value") }
    ) { (key, value) ->
        storage?.set(key, value)
        JSONObject()
    },
    call("storage.delete", Gate.Free("Only the routine's own storage"), { anyText("key") }) { key ->
        storage?.delete(key)
        JSONObject()
    },
    call("storage.keys", Gate.Free("Only the routine's own storage"), {}) {
        JSONObject().put("keys", JSONArray(storage?.keys().orEmpty()))
    },
    call("base64.encode", COMPUTES, { input("text") to flag("urlSafe") }) { (text, urlSafe) ->
        value(base64Encode(text.toByteArray(), urlSafe))
    },
    call("base64.decode", COMPUTES, { input("data") }) { value(base64Decode(it)) },
    call("crypto.hash", COMPUTES, { Triple(input("text"), text("algorithm"), text("encoding")) }) {
        (text, algorithm, encoding) ->
        value(hashOf(text, algorithm, encoding))
    },
    call("crypto.hmac", COMPUTES, { signing() }) {
        value(hmacOf(it.message, it.key, it.keyEncoding, it.algorithm, it.encoding))
    },
    call("crypto.randomBytes", COMPUTES, { long("count") to text("encoding") }) { (count, encoding) ->
        value(randomBytes(count, encoding))
    },
    // Android's randomUUID takes its bytes from SecureRandom
    call("crypto.randomUUID", COMPUTES, {}) { value(UUID.randomUUID().toString()) }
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
    access: Access? = null,
    limit: Limit? = null,
    answer: suspend RunContext.(A) -> JSONObject
): Call<A> = object : Call<A>(name, gate, access, limit) {
    override fun read(args: Args) = args.read()
    override suspend fun answer(run: RunContext, args: A) = run.answer(args)
}

private fun wallpaperScreen(name: String) =
    requireNotNull(WallpaperScreen.entries.firstOrNull { it.name.lowercase() == name }) {
        "display.setWallpaper() takes \"home\", \"lock\" or \"both\""
    }

private fun value(value: Any?) = JSONObject().put("value", value ?: JSONObject.NULL)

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

/** How long to wait before a request that got no answer is sent again. */
internal var retryDelayMs = 10_000L

/** An answer that isn't a success, with all of it. */
class HttpStatusException(val response: JSONObject) : Exception("The server answered ${response.getInt("status")}")

/** The options of a request, apart from those that are about sending it. */
private class RequestOptions(options: JSONObject?) {
    val sent: JSONObject? = options?.let { JSONObject(it.toString()) }
    val attempts: Int
    val throwOnError: Boolean

    init {
        sent?.keys()?.forEach { require(it in REQUEST_OPTIONS) { "Unknown option: \"$it\"" } }
        val count = sent?.remove("attempts") ?: 1
        require(count is Int && count in 1..MAX_ATTEMPTS) { "\"attempts\" must be from 1 to $MAX_ATTEMPTS" }
        attempts = count
        val strict = sent?.remove("throwOnError") ?: true
        require(strict is Boolean) { "\"throwOnError\" must be true or false" }
        throwOnError = strict
        if (sent?.has("json") == true) {
            require(!sent.has("body")) { "Use \"body\" or \"json\", not both" }
            val value = sent.remove("json")
            sent.put("body", if (value is String) JSONObject.quote(value) else value.toString())
            val headers = sent.optJSONObject("headers") ?: JSONObject().also { sent.put("headers", it) }
            if (headers.keys().asSequence().none { it.equals("Content-Type", ignoreCase = true) }) {
                headers.put("Content-Type", "application/json")
            }
        }
    }
}

private const val MAX_ATTEMPTS = 5
private val REQUEST_OPTIONS = setOf("method", "headers", "body", "json", "redirect", "attempts", "throwOnError")

private suspend fun RunContext.send(url: String, options: RequestOptions): JSONObject {
    var attempt = 1
    while (true) {
        try {
            // The time a request may take starts when it does
            val response = fetches.withPermit {
                cancellableFetch(url, options.sent, permissions, onAnswer = phone::logRequest)
            }
            // A redirect is only seen when the script asked for it
            if (options.throwOnError && response.getInt("status") >= 400) throw HttpStatusException(response)
            return response
        } catch (e: IOException) {
            if (attempt++ >= options.attempts) throw e
            delay(retryDelayMs)
            if (!use(FETCHES)) throw LimitExceededException("http.request() can be used ${FETCHES.max} times in a run")
        }
    }
}
