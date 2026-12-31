package com.gowthamg.automaton

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask

/** The [DebugLog.add] routine of what the Playground does. */
const val PLAYGROUND = "playground"

private const val FILE = "debug.log"
private const val OLDER_FILE = "debug.1.log"

/** A link: its scheme, then any user name, password and host, then the rest, which can hold keys. */
private val LINK = Regex("""(?i)(https?://)([^\s<>"/?#\\]*)[^\s<>"]*""")

/** [text] with every link cut to its host. */
fun cutLinks(text: String): String = LINK.replace(text) { link ->
    val host = link.groupValues[2].substringAfterLast('@').takeWhile { it.isLetterOrDigit() || it in ".-:[]_%" }
    link.groupValues[1] + host
}

/** V8 quotes what it couldn't parse, which can be a whole answer. */
private val PARSED_TEXT = Regex(""""[\s\S]*" is not valid JSON""")

/** Of one error, in the part that anyone may see. */
private const val MAX_SAFE_ERROR = 200

/** A shorter start of a secret could be any word. */
private const val MIN_CUT_SECRET = 4

/** How [secret] may look in a link or in text that a script made. */
private fun spellings(secret: String): List<String> {
    val form = URLEncoder.encode(secret, "UTF-8")
    val component = form.replace("+", "%20").replace("%21", "!").replace("%27", "'")
        .replace("%28", "(").replace("%29", ")").replace("%7E", "~")
    val encoded = listOf(form, form.replace("+", "%20"), component)
    val lowerCase = encoded.map { text -> Regex("%[0-9A-F]{2}").replace(text) { it.value.lowercase() } }
    val json = secret.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
    return encoded + lowerCase + json + secret
}

private fun indented(text: String) = text.lines().joinToString("\n    ")

/** [event] without the name of a Wi-Fi network or Bluetooth device. */
fun safeEvent(event: String): String = when {
    event.startsWith("Connected to ") -> "connected to a network or device"
    event.startsWith("Disconnected from ") -> "disconnected from a network or device"
    else -> event
}

/** How a run went, for the log. */
fun runText(event: String, success: Boolean, durationMs: Long, errors: List<String>): String {
    val result = if (success) "ok" else "failed"
    val seconds = "%.1f".format(Locale.ROOT, durationMs / 1000.0)
    val safe = errors.map { cutLinks(PARSED_TEXT.replace(it, "\"…\" is not valid JSON")).cutTo(MAX_SAFE_ERROR) }
    val why = if (safe.isEmpty()) "" else ": " + safe.joinToString("; ")
    return "$result, $seconds s, started by ${safeEvent(event)}$why"
}

fun skipText(reason: SkipReason): String = when (reason) {
    is SkipReason.NotMet -> "conditions not met"
    SkipReason.StillRunning -> "still running"
    SkipReason.QueueFull -> "too many waiting"
    SkipReason.NotStarted -> "Android didn't let Automaton start"
}

/** What came back for a request. The [url] is where the redirects led. */
data class RequestInfo(
    val url: URL,
    val status: Int,
    val bytes: Long?,
    /** By name in lower case. */
    val headers: Map<String, String>,
    /** Tells whether two downloads got the same picture. */
    val fingerprint: String?,
    /** What the routine asked for, before any redirects. */
    val asked: URL? = null,
    /** Why there was no answer. */
    val failure: String? = null
)

/** The whole link, and the one that was asked for if it led elsewhere. */
fun requestDetail(info: RequestInfo): String {
    val got = info.url.toString()
    val asked = info.asked?.toString()
    return if (asked == null || asked == got) got else "$asked -> $got"
}

/** Those that tell how old an answer is, and whether it came from a cache. */
val LOGGED_HEADERS = listOf("date", "cache-control", "age", "x-cache", "x-vercel-cache", "cf-cache-status")

/** Without the path and query. */
fun requestText(info: RequestInfo): String = buildList {
    val host = info.url.authority.substringAfterLast('@')
    add(if (info.failure == null) "$host ${info.status}" else "$host failed: ${info.failure}")
    info.bytes?.let { add("${(it + 1023) / 1024} KB") }
    info.fingerprint?.let { add("picture $it") }
    LOGGED_HEADERS.forEach { name -> info.headers[name]?.let { add("$name $it") } }
}.joinToString(", ")

/** How much of a detail, such as what a run printed, is kept. */
private const val MAX_LOGGED_DETAIL = 2048

/**
 * A rolling log of what Automaton did, for the user to share. Each entry has a text that is safe to post
 * anywhere, and may have a detail that is only shared if the user asks for it. Writing never throws.
 */
class DebugLog(
    private val dir: File,
    private val maxBytes: Long = 500 * 1024,
    private val now: () -> Long = System::currentTimeMillis,
    /** Gets every new entry, without its detail. */
    private val mirror: (String) -> Unit = {},
    private val executor: Executor = Executors.newSingleThreadExecutor()
) {
    private val secrets: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Whether a line that was cut off, when the process was killed, has been ended. */
    private var isChecked = false

    /** From now on, these are written as `***`. */
    fun hide(secrets: Collection<String>) {
        secrets.filter { it.isNotBlank() }.forEach { this.secrets.addAll(spellings(it)) }
    }

    /** [routine] is the ID of the routine this is about, if any. */
    fun add(routine: String?, event: String, text: String, detail: String? = null) {
        runCatching {
            val entry = JSONObject()
                .put("at", now())
                .putOpt("routine", routine)
                .put("event", event)
                .put("text", mask(text))
                // Cut after masking, so that no part of a secret is left at the end
                .putOpt("detail", detail?.let { mask(it).cutTo(MAX_LOGGED_DETAIL) })
            executor.execute {
                // Apart, so that neither the file nor logcat failing keeps the line from the other
                runCatching { write(entry.toString()) }
                runCatching { mirror(line(entry, withDetails = false)) }
            }
        }
    }

    /** The [header] and every entry, oldest first. */
    fun export(header: String, withDetails: Boolean): String {
        // On the same thread as the writes, so that it has all that was added before
        val task = FutureTask {
            val entries = listOf(OLDER_FILE, FILE).flatMap { name ->
                runCatching { File(dir, name).readLines() }.getOrDefault(emptyList())
            }
            entries.mapNotNull { runCatching { line(JSONObject(it), withDetails) }.getOrNull() }
        }
        executor.execute(task)
        return (listOf(header) + task.get()).joinToString("") { "$it\n" }
    }

    /** [text] without secrets, also one that was cut off at its end. */
    fun mask(text: String): String {
        // Longest first, in case one secret holds another
        val sorted = secrets.sortedByDescending { it.length }
        val result = sorted.fold(text) { done, secret -> done.replace(secret, "***") }
        val cut = sorted.maxOfOrNull { secret ->
            (secret.length - 1 downTo MIN_CUT_SECRET).firstOrNull { result.endsWith(secret.take(it)) } ?: 0
        } ?: 0
        return if (cut == 0) result else result.dropLast(cut) + "***"
    }

    private fun write(entry: String) {
        dir.mkdirs()
        val file = File(dir, FILE)
        if (!isChecked) {
            if (file.length() > 0 && !file.readText().endsWith("\n")) file.appendText("\n")
            isChecked = true
        }
        if (file.length() > maxBytes) {
            val older = File(dir, OLDER_FILE)
            older.delete()
            file.renameTo(older)
        }
        file.appendText("$entry\n")
    }

    private fun line(entry: JSONObject, withDetails: Boolean): String = buildString {
        append(SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(Date(entry.getLong("at"))))
        append("  ")
        val routine = entry.optString("routine")
        if (routine.isNotEmpty()) append('[').append(if (routine == PLAYGROUND) routine else routine.take(8)).append("] ")
        append(entry.getString("event").padEnd(10)).append(' ').append(indented(entry.getString("text")))
        if (withDetails && entry.has("detail")) {
            // Indented, so that output of several lines can't pass for entries
            append(" | ").append(indented(entry.getString("detail")))
        }
    }
}

/** The app's one log. */
object Logs {
    @Volatile
    private var log: DebugLog? = null

    @Synchronized
    fun init(context: Context) {
        if (log != null) return
        log = DebugLog(File(context.applicationContext.filesDir, "log"), mirror = { Log.i("Automaton", it) })
    }

    fun get(): DebugLog? = log
}
