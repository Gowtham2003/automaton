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

/** The start of a link: its scheme, any user name and password, and its host. The rest can hold keys. */
private val LINK = Regex("""(?i)\b(https?://)(?:[^\s/?#"'<>]*@)?([^\s/?#"'<>,)]*)[^\s"'<>,)]*""")

/** [text] with every link cut to its host. */
fun cutLinks(text: String): String = LINK.replace(text) { it.groupValues[1] + it.groupValues[2] }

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
    val why = if (errors.isEmpty()) "" else ": " + cutLinks(errors.joinToString("; "))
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
    val asked: URL? = null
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
    add("${info.url.authority.substringAfterLast('@')} ${info.status}")
    info.bytes?.let { add("${(it + 1023) / 1024} KB") }
    info.fingerprint?.let { add("picture $it") }
    LOGGED_HEADERS.forEach { name -> info.headers[name]?.let { add("$name $it") } }
}.joinToString(", ")

/** How much of what a run printed is kept. */
const val MAX_LOGGED_OUTPUT = 2048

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
        secrets.filter { it.isNotBlank() }.forEach {
            val encoded = URLEncoder.encode(it, "UTF-8")
            this.secrets.addAll(listOf(it, encoded, encoded.replace("+", "%20")))
        }
    }

    /** [routine] is the ID of the routine this is about, if any. */
    fun add(routine: String?, event: String, text: String, detail: String? = null) {
        val entry = JSONObject()
            .put("at", now())
            .putOpt("routine", routine)
            .put("event", event)
            .put("text", masked(text))
            .putOpt("detail", detail?.let(::masked))
        executor.execute {
            runCatching {
                write(entry.toString())
                mirror(line(entry, withDetails = false))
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

    private fun masked(text: String) =
        // Longest first, in case one secret holds another
        secrets.sortedByDescending { it.length }.fold(text) { result, secret -> result.replace(secret, "***") }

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
        append(entry.getString("event").padEnd(10)).append(' ').append(entry.getString("text"))
        if (withDetails && entry.has("detail")) {
            // Indented, so that output of several lines can't pass for entries
            append(" | ").append(entry.getString("detail").lines().joinToString("\n    "))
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
