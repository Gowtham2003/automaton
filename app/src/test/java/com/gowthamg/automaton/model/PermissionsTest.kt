package com.gowthamg.automaton.model

import com.gowthamg.automaton.net.httpFetch
import com.gowthamg.automaton.plugin.addedIn
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class PermissionsTest {

    private fun allows(host: String, url: String) =
        runCatching { Permissions(network = setOf(host)).requireHost(URL(url)) }
            .onFailure { assertTrue("$it", it is PermissionDeniedException) }
            .isSuccess

    @Test
    fun `hosts match exactly and ignore case and port`() {
        assertTrue(allows("api.example.com", "https://API.example.com:8443/x"))
        assertTrue(!allows("example.com", "https://api.example.com"))
        assertTrue(!allows("example.com", "https://example.com.evil.test"))
        assertTrue(!allows("example.com", "https://notexample.com"))
    }

    @Test
    fun `a wildcard matches subdomains only`() {
        assertTrue(allows("*.example.com", "https://a.b.example.com"))
        assertTrue(!allows("*.example.com", "https://example.com"))
        assertTrue(!allows("*.example.com", "https://evilexample.com"))
        assertTrue(allows("*", "https://[::1]/"))
    }

    @Test
    fun `plain http must be declared`() {
        assertTrue(!allows("example.com", "http://example.com"))
        assertTrue(!allows("*", "http://example.com"))
        assertTrue(allows("http://example.com", "http://example.com"))
        assertTrue(allows("http://example.com", "https://example.com"))
        assertTrue(!allows("http://example.com", "http://evil.test"))
        assertTrue(allows("http://*.example.com", "http://a.example.com"))
        assertTrue(allows("http://*", "http://evil.test"))
        assertEquals(
            setOf("http://192.168.1.5"),
            Permissions.fromJson(JSONObject("""{"network":["HTTP://192.168.1.5"]}""")).network
        )
    }

    @Test
    fun `ambiguous urls are refused`() {
        // Desktop Java already rejects a backslash before the host; Android may not
        assertTrue(!allows("example.com", "https://example.com/\\@evil.test"))
        assertTrue(!allows("example.com", "https://user@example.com/"))
        assertTrue(!allows("*.example.com", "https://evil.test%2F.example.com/"))
    }

    @Test
    fun `nothing is allowed by default`() {
        val none = Permissions.fromJson(JSONObject())
        assertEquals(emptySet<Permission>(), none.granted)
        assertThrows(PermissionDeniedException::class.java) { none.requireHost(URL("https://example.com")) }
    }

    @Test
    fun `every permission survives saving`() {
        val all = Permissions(
            setOf("a.com"), granted = Permission.entries.toSet()
        )
        assertEquals(all, Permissions.fromJson(all.toJson()))
        val some = Permissions(granted = setOf(Permission.SOUND))
        assertEquals(some, Permissions.fromJson(some.toJson()))
    }

    @Test fun savedPermissionsReadTheSame() {
        val saved = """{"network":["a.com"],"notify":true,"sound":false,"display":true}"""
        assertEquals(
            Permissions(setOf("a.com"), setOf(Permission.NOTIFY, Permission.DISPLAY)),
            Permissions.fromJson(JSONObject(saved))
        )
    }

    @Test fun jsonHasEveryPermission() {
        assertEquals(
            Permission.entries.map { it.key }.toSet() + "network",
            Permissions().toJson().keys().asSequence().toSet()
        )
    }

    @Test fun anyNewPermissionIsSeenOnUpdate() {
        Permission.entries.forEach {
            assertEquals(setOf(it), Permissions().addedIn(Permissions(granted = setOf(it))).granted)
        }
    }

    @Test
    fun `unknown permissions and bad values are errors`() {
        listOf(
            """{"contacts":true}""", """{"notify":"sure"}""", """{"network":true}""",
            """{"network":["https://example.com"]}""", """{"network":["a.*.com"]}""", """{"network":["*."]}"""
        ).forEach { json ->
            assertThrows(json, Exception::class.java) { Permissions.fromJson(JSONObject(json)) }
        }
    }

    // — fetch, against a local server that redirects /redirect?<code> to `redirectTo` —

    private fun withServer(redirectTo: (port: Int) -> String, block: (port: Int, requests: List<String>) -> Unit) {
        ServerSocket(0, 10, InetAddress.getByName("127.0.0.1")).use { server ->
            val requests = CopyOnWriteArrayList<String>()
            thread(isDaemon = true) {
                while (true) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    socket.use {
                        val reader = it.getInputStream().bufferedReader()
                        val lines = generateSequence { reader.readLine() }.takeWhile { l -> l.isNotEmpty() }.toList()
                        val length = lines.firstOrNull { l -> l.startsWith("Content-Length:", true) }
                            ?.substringAfter(':')?.trim()?.toInt() ?: 0
                        val body = String(CharArray(length).also { chars -> var n = 0
                            while (n < length) n += reader.read(chars, n, length - n)
                        })
                        val auth = if (lines.any { l -> l.startsWith("Authorization:", true) }) " auth" else ""
                        requests += lines[0].removeSuffix(" HTTP/1.1") + auth + if (body.isEmpty()) "" else " $body"
                        val code = Regex("/redirect\\?(\\d+)").find(lines[0])?.groupValues?.get(1)
                        val head = if (code == null) "200 OK" else "$code X\r\nLocation: ${redirectTo(server.localPort)}"
                        it.getOutputStream().write("HTTP/1.1 $head\r\nContent-Length: 2\r\nConnection: close\r\n\r\nhi".toByteArray())
                    }
                }
            }
            block(server.localPort, requests)
        }
    }

    private val loopback = Permissions(network = setOf("http://127.0.0.1"))
    private val post = JSONObject("""{"method":"POST","body":"data","headers":{"Authorization":"secret"}}""")

    @Test
    fun `redirects to an allowed host are followed like standard fetch`() =
        withServer({ "/end" }) { port, requests ->
            assertEquals("hi", httpFetch("http://127.0.0.1:$port/redirect?302", post, loopback).getString("body"))
            assertEquals(200, httpFetch("http://127.0.0.1:$port/redirect?307", post, loopback).getInt("status"))
            assertEquals(
                listOf(
                    "POST /redirect?302 auth data", "GET /end auth",
                    "POST /redirect?307 auth data", "POST /end auth data"
                ),
                requests
            )
        }

    @Test
    fun `a redirect to another host is refused before connecting`() =
        withServer({ "http://localhost:$it/end" }) { port, requests ->
            assertThrows(PermissionDeniedException::class.java) {
                httpFetch("http://127.0.0.1:$port/redirect?302", null, loopback)
            }
            assertEquals(listOf("GET /redirect?302"), requests)
        }

    @Test
    fun `a manual redirect is returned without connecting to the other host`() =
        withServer({ "http://localhost:$it/end" }) { port, requests ->
            val url = "http://127.0.0.1:$port/redirect?301"
            val response = httpFetch(url, JSONObject("""{"redirect":"manual"}"""), loopback)
            assertEquals(301, response.getInt("status"))
            assertEquals(listOf("GET /redirect?301"), requests)
            assertThrows(IllegalArgumentException::class.java) {
                httpFetch(url, JSONObject("""{"redirect":"error"}"""), loopback)
            }
        }

    @Test
    fun `unrestricted scripts follow redirects anywhere without leaking credentials`() =
        withServer({ "http://localhost:$it/end" }) { port, requests ->
            httpFetch("http://127.0.0.1:$port/redirect?307", post, null)
            assertEquals(listOf("POST /redirect?307 auth data", "POST /end data"), requests)
        }

    @Test
    fun `redirect loops and other protocols are errors`() =
        withServer({ "/redirect?302" }) { port, _ ->
            assertThrows(IllegalStateException::class.java) {
                httpFetch("http://127.0.0.1:$port/redirect?302", null, loopback)
            }
            assertThrows(IllegalArgumentException::class.java) { httpFetch("file:///etc/hosts", null, null) }
        }

    @Test
    fun `restricted scripts can't set the Host header`() {
        assertThrows(PermissionDeniedException::class.java) {
            httpFetch("http://127.0.0.1/", JSONObject("""{"headers":{"host":"evil.test"}}"""), loopback)
        }
    }

    @Test fun summaryNamesTheHostOfASetting() {
        val server = Setting("server", SettingType.URL, "Server", "http://a.com/path")
        val permissions = Permissions(setOf("setting:server"))
        assertEquals(
            listOf(PermissionSummary("Connect to a.com, the address in \"Server\", without encryption", true)),
            permissions.summarize(listOf(server))
        )
        assertEquals(
            listOf(PermissionSummary("Connect to mine.example, the address in \"Server\"")),
            permissions.summarize(listOf(server), mapOf("server" to "https://mine.example"))
        )
    }

    @Test fun summaryOfEveryPermission() {
        val all = Permissions(
            setOf("a.com"), granted = Permission.entries.toSet()
        )
        assertEquals(
            listOf(
                PermissionSummary("Connect to a.com"),
                PermissionSummary("Show notifications"),
                PermissionSummary("Read the battery, network, sound and screen settings"),
                PermissionSummary("See the name of your Wi-Fi network, and send it to the places above", true),
                PermissionSummary("Ring an alarm, speak, control media, change the volume and silence the phone"),
                PermissionSummary("Open apps and any website", true),
                PermissionSummary("Replace the text you last copied"),
                PermissionSummary("Change the screen's brightness and how long it stays on"),
                PermissionSummary("Replace your wallpaper"),
                PermissionSummary("Read the notifications that start it, and send them to the places above", true),
                PermissionSummary("Read the texts that start it, including one-time codes, and send them to the places above", true),
                PermissionSummary("Read your calendar events, and send them to the places above", true),
                PermissionSummary("Add events to your calendar", true),
                PermissionSummary("See what's playing, and send it to the places above", true)
            ),
            all.summarize(emptyList())
        )
        assertEquals(
            listOf(
                PermissionSummary("Read the notifications that start it", true),
                PermissionSummary("See what's playing", true)
            ),
            Permissions(granted = setOf(Permission.READ_NOTIFICATIONS, Permission.NOW_PLAYING)).summarize(emptyList())
        )
    }

    @Test fun summaryWarnsAboutWildcardsThatCoverAnyonesSite() {
        fun summary(host: String) = Permissions(setOf(host)).summarize(emptyList()).single()
        assertEquals(PermissionSummary("Connect to any website ending in .com", true), summary("*.com"))
        assertEquals(true, summary("*.co.uk").isWarning)
        assertEquals(PermissionSummary("Connect to any site under example.com"), summary("*.example.com"))
    }
}
