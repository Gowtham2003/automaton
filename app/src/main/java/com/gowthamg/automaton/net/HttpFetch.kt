package com.gowthamg.automaton.net

import com.gowthamg.automaton.model.PermissionDeniedException
import com.gowthamg.automaton.model.Permissions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private const val MAX_REDIRECTS = 10

/** For a whole fetch: the connection's own timeouts don't stop a server that sends a little at a time. */
private const val MAX_FETCH_MS = 60_000L

/** A response is held in memory, here and in the script. */
private const val MAX_BODY_MB = 5
/** Of a picture, which is kept in a file. */
private const val MAX_IMAGE_MB = 20
private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

/**
 * [httpFetch] that ends when it is cancelled or takes too long, by closing the connection it is blocked on.
 * It throws an [IOException] only if nothing answered, so only then is it safe to send the request again.
 */
internal suspend fun cancellableFetch(
    url: String,
    opts: JSONObject?,
    permissions: Permissions?,
    maxMs: Long = MAX_FETCH_MS,
    onAnswer: (RequestInfo) -> Unit = {}
): JSONObject {
    val isAnswered = AtomicBoolean()
    return try {
        logged(url, onAnswer) { answer ->
            cancellable("http.request()", maxMs) {
                httpFetch(url, opts, permissions, it, answer) { isAnswered.set(true) }
            }
        }
    } catch (e: IOException) {
        if (!isAnswered.get()) throw e
        throw IllegalStateException(e.message, e)
    }
}

/** Runs [block], and also tells [onAnswer] of a request to [url] that got no answer. */
private suspend fun <T> logged(
    url: String,
    onAnswer: (RequestInfo) -> Unit,
    block: suspend (onAnswer: (RequestInfo) -> Unit) -> T
): T {
    var isAnswered = false
    try {
        return block {
            isAnswered = true
            onAnswer(it)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val target = runCatching { URL(url) }.getOrNull()
        // Only the kind of failure: its message can quote the link
        if (!isAnswered && target != null) {
            onAnswer(RequestInfo(target, 0, null, emptyMap(), null, failure = e.javaClass.simpleName))
        }
        throw e
    }
}

/** Runs a blocking [request], which hands each connection it makes to its argument before using it. */
private suspend fun <T> cancellable(
    function: String,
    maxMs: Long,
    request: ((HttpURLConnection) -> Unit) -> T
): T = coroutineScope {
    val connection = AtomicReference<HttpURLConnection>()
    val result = async(Dispatchers.IO) {
        runCatching {
            request {
                connection.set(it)
                // Nothing more is sent once cancelled
                ensureActive()
            }
        }
    }
    try {
        val answer = withTimeoutOrNull(maxMs) { result.await() }
            ?: throw SocketTimeoutException("$function took longer than ${maxMs / 1000} seconds")
        answer.getOrThrow()
    } finally {
        if (!result.isCompleted) {
            result.cancel()
            connection.get()?.disconnect()
        }
    }
}

/**
 * Writes what [url] answers with to [file], for `setWallpaper`. Redirects are followed and checked against
 * [permissions] like those of `atm.http`. Throws unless the answer is a success of at most [maxBytes].
 */
internal suspend fun downloadImage(
    url: String,
    permissions: Permissions?,
    file: File,
    maxBytes: Long = MAX_IMAGE_MB * 1024L * 1024,
    onAnswer: (RequestInfo) -> Unit = {}
) = logged(url, onAnswer) { answer ->
    cancellable("display.setWallpaper()", MAX_FETCH_MS) { onConnection ->
        request(url, null, permissions, "display.setWallpaper()", onConnection) { conn ->
            val code = conn.responseCode
            if (code !in 200..299) answer(conn.answer(url, null, null))
            check(code in 200..299) { "The server answered $code instead of an image" }
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    input.copyUpTo(output, maxBytes) { "The image is larger than ${maxBytes / (1024 * 1024)} MB" }
                }
            }
            answer(conn.answer(url, file.length(), runCatching { fingerprint(file) }.getOrNull()))
        }
    }
}

/**
 * A request of `atm.http`. Follows redirects itself so that every hop is checked against
 * [permissions]; null permissions allow any host. With the option `redirect: 'manual'` it returns
 * the redirect itself instead.
 */
internal fun httpFetch(
    url: String,
    opts: JSONObject?,
    permissions: Permissions?,
    onConnection: (HttpURLConnection) -> Unit = {},
    onAnswer: (RequestInfo) -> Unit = {},
    onStatus: () -> Unit = {}
): JSONObject = request(url, opts, permissions, "http.request()", onConnection, onStatus) { conn ->
    val code = conn.responseCode
    // errorStream is null when an error response has no body
    val text = (if (code < 400) conn.inputStream else conn.errorStream)?.use { it.readBody() } ?: ""
    onAnswer(conn.answer(url, text.toByteArray().size.toLong(), null))
    JSONObject().put("status", code).put("ok", code in 200..299).put("headers", conn.headers()).put("body", text)
}

/** By their names in lower case, with the values of a repeated one joined. */
private fun HttpURLConnection.headers(): JSONObject {
    val headers = JSONObject()
    // By number: the map of all of them lists repeated values backwards on some Java versions
    var index = 0
    while (true) {
        val value = getHeaderField(index) ?: return headers
        // The status line has no name
        getHeaderFieldKey(index)?.lowercase()?.let { name ->
            headers.put(name, if (headers.has(name)) "${headers.getString(name)}, $value" else value)
        }
        index++
    }
}

/**
 * Sends the request of [function] to [url] and gives [read] the answer. Every hop of a redirect is checked
 * against [permissions].
 */
private fun <T> request(
    url: String,
    opts: JSONObject?,
    permissions: Permissions?,
    function: String,
    onConnection: (HttpURLConnection) -> Unit,
    onStatus: () -> Unit = {},
    read: (HttpURLConnection) -> T
): T {
    var method = (opts?.optString("method", "GET") ?: "GET").uppercase()
    var body = opts?.takeUnless { it.isNull("body") }?.get("body")?.toString()?.toByteArray()
    // HttpURLConnection would silently turn a GET with a body into a POST
    require(body == null || (method != "GET" && method != "HEAD")) { "$method request cannot have a body" }

    val headers = sortedMapOf<String, String>(String.CASE_INSENSITIVE_ORDER)
    // Same default as standard fetch; script headers can override it
    if (body != null) headers["Content-Type"] = "text/plain;charset=UTF-8"
    opts?.optJSONObject("headers")?.let { json -> json.keys().forEach { headers[it] = json.getString(it) } }
    // On a shared server, a Host header could reach a site that isn't in the permission list
    if (permissions != null && "Host" in headers) {
        throw PermissionDeniedException("$function can't set the Host header")
    }

    val redirect = opts?.optString("redirect", "follow") ?: "follow"
    require(redirect == "follow" || redirect == "manual") { "redirect must be \"follow\" or \"manual\"" }

    // The exception for a link without a scheme quotes all of it
    var target = requireNotNull(runCatching { URL(url) }.getOrNull()) {
        // Not starting with the function's name, which scripts and tests tell limits apart by
        "The link for $function needs to start with http:// or https://"
    }
    repeat(MAX_REDIRECTS + 1) {
        require(target.protocol == "http" || target.protocol == "https") { "$function supports only http and https" }
        permissions?.requireHost(target, function)

        val conn = target.openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
            onConnection(conn)
            body?.let { bytes ->
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }

            val code = conn.responseCode
            onStatus()
            val location = if (code in REDIRECT_CODES && redirect == "follow") conn.getHeaderField("Location") else null
            if (location == null) return read(conn)

            val next = URL(target, location)
            // As in standard fetch
            if ((code == 303 && method != "HEAD") || (code in 301..302 && method == "POST")) {
                method = "GET"
                body = null
                headers.remove("Content-Type")
            }
            if (next.protocol != target.protocol || next.authority != target.authority) {
                headers.remove("Authorization")
                headers.remove("Cookie")
            }
            target = next
        } finally {
            conn.disconnect()
        }
    }
    error("Too many redirects")
}

private fun InputStream.readBody(): String {
    val body = ByteArrayOutputStream()
    copyUpTo(body, MAX_BODY_MB * 1024L * 1024) { "The response is larger than $MAX_BODY_MB MB" }
    return body.toString("UTF-8")
}

private fun InputStream.copyUpTo(output: OutputStream, maxBytes: Long, tooLarge: () -> String) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val count = read(buffer)
        if (count < 0) return
        total += count
        require(total <= maxBytes, tooLarge)
        output.write(buffer, 0, count)
    }
}

private fun HttpURLConnection.answer(asked: String, bytes: Long?, fingerprint: String?) = RequestInfo(
    url, responseCode, bytes,
    LOGGED_HEADERS.mapNotNull { name -> getHeaderField(name)?.let { name to it } }.toMap(), fingerprint, URL(asked)
)

/** The start of the SHA-256 of [file]. */
private fun fingerprint(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().take(4).joinToString("") { "%02x".format(it) }
}
