package com.gowthamg.automaton

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

private const val MAX_REDIRECTS = 10

/** For a whole fetch: the connection's own timeouts don't stop a server that sends a little at a time. */
private const val MAX_FETCH_MS = 60_000L

/** A response is held in memory, here and in the script. */
private const val MAX_BODY_MB = 5
private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

/** [httpFetch] that ends when it is cancelled or takes too long, by closing the connection it is blocked on. */
internal suspend fun cancellableFetch(
    url: String,
    opts: JSONObject?,
    permissions: Permissions?,
    maxMs: Long = MAX_FETCH_MS
): JSONObject = coroutineScope {
    val connection = AtomicReference<HttpURLConnection>()
    val request = async(Dispatchers.IO) {
        runCatching {
            httpFetch(url, opts, permissions) {
                connection.set(it)
                // Nothing more is sent once cancelled
                ensureActive()
            }
        }
    }
    try {
        checkNotNull(withTimeoutOrNull(maxMs) { request.await() }) {
            "fetch() took longer than ${maxMs / 1000} seconds"
        }.getOrThrow()
    } finally {
        if (!request.isCompleted) {
            request.cancel()
            connection.get()?.disconnect()
        }
    }
}

/**
 * The script API's `fetch`. Follows redirects itself so that every hop is checked against
 * [permissions]; null permissions allow any host. With the option `redirect: 'manual'` it returns
 * the redirect itself instead.
 */
internal fun httpFetch(
    url: String,
    opts: JSONObject?,
    permissions: Permissions?,
    onConnection: (HttpURLConnection) -> Unit = {}
): JSONObject {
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
        throw PermissionDeniedException("fetch() can't set the Host header")
    }

    val redirect = opts?.optString("redirect", "follow") ?: "follow"
    require(redirect == "follow" || redirect == "manual") { "redirect must be \"follow\" or \"manual\"" }

    var target = URL(url)
    repeat(MAX_REDIRECTS + 1) {
        require(target.protocol == "http" || target.protocol == "https") { "fetch() supports only http and https" }
        permissions?.requireHost(target)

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
            val location = if (code in REDIRECT_CODES && redirect == "follow") conn.getHeaderField("Location") else null
            if (location == null) {
                // errorStream is null when an error response has no body
                val text = (if (code < 400) conn.inputStream else conn.errorStream)
                    ?.use { it.readBody() } ?: ""
                return JSONObject().put("status", code).put("ok", code in 200..299).put("body", text)
            }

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
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return body.toString("UTF-8")
        require(body.size() + count <= MAX_BODY_MB * 1024 * 1024) { "The response is larger than $MAX_BODY_MB MB" }
        body.write(buffer, 0, count)
    }
}
