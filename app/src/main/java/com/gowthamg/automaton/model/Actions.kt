package com.gowthamg.automaton.model

import com.gowthamg.automaton.ui.common.appName
import org.json.JSONArray
import org.json.JSONObject

/**
 * One step of an automation made without code. [toScript] turns a list of them into its script.
 * Texts can contain a [Placeholder].
 */
sealed class Action {
    data class Notify(val title: String, val text: String) : Action()
    data class Alarm(val title: String, val text: String) : Action()
    data class Speak(val text: String) : Action()

    /** What comes after it only happens if the user answers yes. */
    data class Ask(val question: String) : Action()

    /** An empty [text] removes what is shown. */
    data class ShowOnWidget(val text: String) : Action()

    data class SetSound(val mode: SoundMode) : Action()
    data class DoNotDisturb(val on: Boolean) : Action()
    data class SetVolume(val type: VolumeType, val percent: Int) : Action()
    data class Torch(val on: Boolean) : Action()
    /** A null [percent] is automatic brightness. */
    data class SetBrightness(val percent: Int?) : Action()
    data class SetScreenTimeout(val seconds: Int) : Action()
    object Vibrate : Action()
    data class ControlMedia(val command: MediaCommand) : Action()

    /** [app] is a package name, empty until one is chosen. */
    data class OpenApp(val app: String) : Action()
    data class OpenLink(val url: String) : Action()
    data class CopyText(val text: String) : Action()
    /** [url] is the address of an image. */
    data class SetWallpaper(val url: String, val screen: WallpaperScreen) : Action()
    data class Wait(val seconds: Int) : Action()

    /** Starts another routine. [routine] is its ID, empty until one is chosen. */
    data class RunRoutine(val routine: String) : Action()

    /**
     * The user's own JavaScript, in which a [Placeholder] means nothing. `return` ends the whole run, as it does in
     * a script. [description] is optional and says what it does.
     */
    data class RunCode(val code: String, val description: String) : Action()
}

/** The names are what `atm.sound.setMode` takes, in capitals. */
enum class SoundMode { SILENT, VIBRATE, NORMAL }

/** The names are what `atm.sound.setVolume` takes, in capitals. */
enum class VolumeType { MEDIA, RING, NOTIFICATION, ALARM }

/** The names are those of `atm.media`'s functions, in capitals. */
enum class MediaCommand { PLAY, PAUSE, NEXT, PREVIOUS }

/** The user writes it as its [key] in braces, and the run fills in [code]. */
enum class Placeholder(val label: String, internal val code: String) {
    BATTERY("Battery level (0 to 100)", "info.battery"),
    // The phone's own date: toISOString() would give the one in UTC. Canadian English writes it as 2026-12-31.
    DATE("Today's date (2026-12-31)", "new Date().toLocaleDateString('en-CA')"),
    APP("App that sent it", "(atm.context.trigger.appName || '')"),
    TITLE("Title", "(atm.context.trigger.title || '')"),
    LOCATION("Where the event is", "(atm.context.trigger.location || '')"),
    SENDER("Who sent the text", "(atm.context.trigger.sender || '')"),
    TEXT("Text", "(atm.context.trigger.text || '')"),
    LINK("Link", "(atm.context.trigger.url || '')");

    val key = "{${name.lowercase()}}"

    companion object {
        /** Those that at least one of these [triggers] has a value for. */
        fun offeredFor(triggers: List<Trigger>): List<Placeholder> = entries.filter { placeholder ->
            when (placeholder) {
                BATTERY, DATE -> true
                APP -> triggers.any { it is Trigger.AppNotification }
                TITLE -> triggers.any { it is Trigger.AppNotification || it is Trigger.CalendarEvent }
                LOCATION -> triggers.any { it is Trigger.CalendarEvent }
                SENDER -> triggers.any { it is Trigger.TextMessage }
                TEXT -> triggers.any {
                    it is Trigger.AppNotification || it is Trigger.TextMessage || it is Trigger.Share
                }
                LINK -> Trigger.Share in triggers
            }
        }
    }
}

/** The names are what `atm.display.setWallpaper` takes, in capitals. */
enum class WallpaperScreen { BOTH, HOME, LOCK }

/** In seconds. */
val WAITS = listOf(5, 10, 30, 60, 120, 180)

/** Offered for the brightness, where null is automatic. */
val BRIGHTNESS_LEVELS = listOf(null, 10, 30, 50, 75, 100)

/** In seconds. */
val SCREEN_TIMEOUTS = listOf(15, 30, 60, 120, 300, 600)

/** Leaves the rest of a script's 5 minutes for the other actions. */
private const val MAX_WAIT_SECONDS = 240

/**
 * What has to be filled in or corrected before this can be saved, or null. [routines] are the IDs of those that can
 * be run, or null if they aren't known.
 */
fun Action.problem(routines: Set<String>? = null): String? = when (this) {
    is Action.RunRoutine -> when {
        routine.isEmpty() -> "Choose a routine"
        routines != null && routine !in routines -> "That routine was deleted. Choose another"
        else -> null
    }
    is Action.Notify -> "Enter a title".takeIf { title.isBlank() }
    is Action.Alarm -> "Enter a title".takeIf { title.isBlank() }
    is Action.Speak -> "Enter what to say".takeIf { text.isBlank() }
    is Action.Ask -> "Enter a question".takeIf { question.isBlank() }
    is Action.CopyText -> "Enter what to copy".takeIf { text.isBlank() }
    is Action.OpenApp -> "Choose an app".takeIf { app.isEmpty() }
    is Action.OpenLink -> when {
        url.isBlank() -> "Enter a link"
        // Only known when it runs
        startsWithPlaceholder(url) -> null
        runCatching { linkScheme(withScheme(url)) }.isFailure -> "Automaton can't open this kind of link"
        else -> null
    }
    is Action.RunCode -> "Write some code".takeIf { code.isBlank() }
    is Action.SetWallpaper -> when {
        url.isBlank() -> "Enter an image link"
        startsWithPlaceholder(url) -> null
        runCatching { linkScheme(withScheme(url)) }.getOrNull() !in setOf("http", "https") ->
            "Use a link that starts with http:// or https://"
        else -> null
    }
    is Action.ShowOnWidget, is Action.SetSound, is Action.DoNotDisturb, is Action.SetVolume, is Action.Torch,
    is Action.Vibrate, is Action.ControlMedia, is Action.Wait, is Action.SetBrightness,
    is Action.SetScreenTimeout -> null
}

/** How long the waits after the first question take, which its answer has to leave time for. */
fun List<Action>.waitingAfterAskMs(): Long =
    dropWhile { it !is Action.Ask }.filterIsInstance<Action.Wait>().sumOf { it.seconds } * 1000L

/** What is wrong with the list itself, or null. */
fun List<Action>.problem(): String? = when {
    isEmpty() -> "Add at least one action"
    last() is Action.Ask -> "Add what to do after you tap Yes"
    filterIsInstance<Action.Wait>().sumOf { it.seconds } > MAX_WAIT_SECONDS ->
        "All waits together can take at most ${MAX_WAIT_SECONDS / 60} minutes"
    else -> null
}

/** With what the user left out of links. */
fun List<Action>.cleaned(): List<Action> = map { action ->
    if (action is Action.OpenLink && action.url.isNotBlank() && !startsWithPlaceholder(action.url)) {
        Action.OpenLink(withScheme(action.url))
    } else if (action is Action.SetWallpaper && action.url.isNotBlank() && !startsWithPlaceholder(action.url)) {
        action.copy(url = withScheme(action.url))
    } else action
}

private fun startsWithPlaceholder(text: String) = Placeholder.entries.any { text.trim().startsWith(it.key) }

/** A name with a dot before the colon is a website and its port. */
private fun withScheme(url: String): String =
    url.trim().let { if (Regex("[A-Za-z][A-Za-z0-9+-]*:.*").matches(it)) it else "https://$it" }

/** The script that does these in order. It is shown to the user, so keep it readable. */
fun List<Action>.toScript(): String {
    val lines = map { it.toCode() }
    val usesInfo = lines.any { it.usesInfo }
    return (listOfNotNull("const info = await atm.device.info();".takeIf { usesInfo }) + lines.map { it.code })
        .joinToString("\n")
}

private class Code(val code: String, val usesInfo: Boolean)

private fun Action.toCode(): Code {
    var usesInfo = false
    fun text(text: String, isLink: Boolean = false): String {
        if (Placeholder.BATTERY.key in text) usesInfo = true
        return textCode(text, isLink)
    }
    // One that fails mustn't stop those after it
    fun waited(call: String) = "try { await $call; } catch (e) { console.error(e.message); }"
    // Only what has to be waited for is awaited, so that one that fails doesn't stop those after it
    val code = when (this) {
        is Action.Notify -> "atm.notify.show(${text(title)}, { text: ${text(text)} });"
        is Action.Alarm -> "atm.alarm.ring(${text(title)}, { text: ${text(text)} });"
        is Action.Speak -> waited("atm.speech.say(${text(text)})")
        is Action.Ask -> "if (await atm.ask.choice(${text(question)}) !== 'Yes') return;"
        is Action.ShowOnWidget -> "atm.widget.set(${text(text)});"
        is Action.SetSound -> "atm.sound.setMode('${mode.name.lowercase()}');"
        is Action.DoNotDisturb -> "atm.sound.setDoNotDisturb($on);"
        is Action.SetVolume -> "atm.sound.setVolume($percent, { stream: '${type.name.lowercase()}' });"
        is Action.Torch -> "atm.device.setTorch($on);"
        is Action.SetBrightness -> "atm.display.setBrightness(${percent ?: "'auto'"});"
        is Action.SetScreenTimeout -> "atm.display.setTimeout($seconds);"
        is Action.Vibrate -> "atm.device.vibrate(500);"
        is Action.ControlMedia -> "atm.media.${command.name.lowercase()}();"
        is Action.OpenApp -> "atm.apps.open(${quoted(app)});"
        is Action.OpenLink -> "atm.apps.openUrl(${text(url, isLink = true)});"
        is Action.CopyText -> "atm.clipboard.copy(${text(text)});"
        is Action.SetWallpaper -> waited(
            "atm.display.setWallpaper(${text(url, isLink = true)}, { screen: '${screen.name.lowercase()}' })"
        )
        is Action.Wait -> "await atm.time.sleep(${seconds * 1000});"
        is Action.RunRoutine -> "atm.routine.run(${quoted(routine)});"
        // In a block, so that its names can't clash with those of other actions. The last line can be a comment.
        is Action.RunCode -> "{\n$code\n}"
    }
    return Code(code, usesInfo)
}

private val PLACEHOLDER = Regex(Placeholder.entries.joinToString("|") { Regex.escape(it.key) })

/** A JavaScript expression for [text] with its placeholders filled in. */
private fun textCode(text: String, isLink: Boolean): String {
    val parts = buildList {
        var end = 0
        PLACEHOLDER.findAll(text).forEach { match ->
            if (match.range.first > end) add(quoted(text.substring(end, match.range.first)))
            val code = Placeholder.entries.first { it.key == match.value }.code
            // Inside a link, spaces and symbols would break it. At the start it is the link itself.
            add(if (isLink && match.range.first > 0) "encodeURIComponent($code)" else code)
            end = match.range.last + 1
        }
        if (end < text.length || isEmpty()) add(quoted(text.substring(end)))
    }
    return parts.joinToString(" + ")
}

private fun quoted(text: String): String = buildString {
    append('\'')
    text.forEach { char ->
        when (char) {
            '\\' -> append("\\\\")
            '\'' -> append("\\'")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\u2028', '\u2029' -> append("\\u%04x".format(java.util.Locale.ROOT, char.code))
            else -> append(char)
        }
    }
    append('\'')
}

/** The form used in saved automations. Packages only have the script. */
object ActionJson {

    fun encode(actions: List<Action>): JSONArray = JSONArray(actions.map { encodeOne(it) })

    /** Throws on anything it doesn't understand, since leaving out a step would change what the rest does. */
    fun decode(array: JSONArray): List<Action> = List(array.length()) { decodeOne(array.getJSONObject(it)) }

    private fun encodeOne(action: Action): JSONObject = when (action) {
        is Action.Notify -> typed("notify").put("title", action.title).put("text", action.text)
        is Action.Alarm -> typed("alarm").put("title", action.title).put("text", action.text)
        is Action.Speak -> typed("speak").put("text", action.text)
        is Action.Ask -> typed("ask").put("question", action.question)
        is Action.ShowOnWidget -> typed("showOnWidget").put("text", action.text)
        is Action.SetSound -> typed("setSound").put("mode", action.mode.name)
        is Action.DoNotDisturb -> typed("doNotDisturb").put("on", action.on)
        is Action.SetVolume -> typed("setVolume").put("volume", action.type.name).put("percent", action.percent)
        is Action.Torch -> typed("torch").put("on", action.on)
        is Action.SetBrightness -> typed("setBrightness").put("percent", action.percent ?: "auto")
        is Action.SetScreenTimeout -> typed("setScreenTimeout").put("seconds", action.seconds)
        is Action.Vibrate -> typed("vibrate")
        is Action.ControlMedia -> typed("controlMedia").put("command", action.command.name)
        is Action.OpenApp -> typed("openApp").put("app", action.app)
        is Action.OpenLink -> typed("openLink").put("url", action.url)
        is Action.CopyText -> typed("copyText").put("text", action.text)
        is Action.SetWallpaper -> typed("setWallpaper").put("url", action.url).put("screen", action.screen.name)
        is Action.Wait -> typed("wait").put("seconds", action.seconds)
        is Action.RunRoutine -> typed("runRoutine").put("routine", action.routine)
        is Action.RunCode -> typed("runCode").put("code", action.code).put("description", action.description)
    }

    private fun typed(type: String) = JSONObject().put("type", type)

    private fun decodeOne(json: JSONObject): Action = when (val type = json.getString("type")) {
        "notify" -> Action.Notify(json.getString("title"), json.getString("text"))
        "alarm" -> Action.Alarm(json.getString("title"), json.getString("text"))
        "speak" -> Action.Speak(json.getString("text"))
        "ask" -> Action.Ask(json.getString("question"))
        "showOnWidget" -> Action.ShowOnWidget(json.getString("text"))
        "setSound" -> Action.SetSound(SoundMode.valueOf(json.getString("mode")))
        "doNotDisturb" -> Action.DoNotDisturb(json.getBoolean("on"))
        "setVolume" ->
            Action.SetVolume(VolumeType.valueOf(json.getString("volume")), json.requireInt("percent", 0..100))
        "torch" -> Action.Torch(json.getBoolean("on"))
        "setBrightness" -> Action.SetBrightness(
            if (json.get("percent") == "auto") null else json.requireInt("percent", 0..100)
        )
        "setScreenTimeout" -> Action.SetScreenTimeout(json.requireInt("seconds", 1..Int.MAX_VALUE / 1000))
        "vibrate" -> Action.Vibrate
        "controlMedia" -> Action.ControlMedia(MediaCommand.valueOf(json.getString("command")))
        "openApp" -> Action.OpenApp(json.getString("app"))
        "openLink" -> Action.OpenLink(json.getString("url"))
        "copyText" -> Action.CopyText(json.getString("text"))
        "setWallpaper" ->
            Action.SetWallpaper(json.getString("url"), WallpaperScreen.valueOf(json.getString("screen")))
        "wait" -> Action.Wait(json.requireInt("seconds", 1..MAX_WAIT_SECONDS))
        "runRoutine" -> Action.RunRoutine(json.getString("routine"))
        "runCode" -> Action.RunCode(json.getString("code"), json.getString("description"))
        else -> throw IllegalArgumentException("Unknown action type: $type")
    }
}
