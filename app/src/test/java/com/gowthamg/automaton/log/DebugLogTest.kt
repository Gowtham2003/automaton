package com.gowthamg.automaton.log

import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.SkipReason
import com.gowthamg.automaton.net.RequestInfo
import com.gowthamg.automaton.net.cancellableFetch
import com.gowthamg.automaton.net.httpFetch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.Executor

class DebugLogTest {
    @get:Rule val folder = TemporaryFolder()

    private val direct = Executor { it.run() }

    private fun log(maxBytes: Long = 500 * 1024, dir: File = folder.root) =
        DebugLog(dir, maxBytes, now = { 0L }, executor = direct)

    @Test
    fun `details are only in the detailed form`() {
        val log = log()
        log.add("3f9a1c2e-aaaa-bbbb", "get", "example.com 200", "https://example.com/?k=1")
        val safe = log.export("head", withDetails = false)
        assertTrue(safe.startsWith("head\n"))
        assertTrue("[3f9a1c2e] get" in safe && "example.com 200" in safe && "k=1" !in safe)
        assertTrue("k=1" in log.export("head", withDetails = true))
    }

    @Test
    fun `links are cut to the host`() = assertEquals(
        "failed: https://host:8080 and http://a.b",
        cutLinks("failed: https://me:pw@host:8080/x?k=1 and http://a.b/y")
    )

    @Test
    fun `network and device names are left out`() {
        assertEquals("connected to a network or device", safeEvent("Connected to HomeNet"))
        assertEquals("disconnected from a network or device", safeEvent("Disconnected from My Buds"))
        assertEquals("07:00 daily", safeEvent("07:00 daily"))
    }

    @Test
    fun `a run says how it went without links`() = assertEquals(
        "failed, 1.2 s, started by manual: The server answered 404 at https://a.b",
        runText("manual", false, 1200, listOf("The server answered 404 at https://a.b/c?d=1"))
    )

    @Test
    fun `every skip has its own words`() = assertEquals(
        listOf("conditions not met", "still running", "too many waiting", "Android didn't let Automaton start"),
        listOf(
            SkipReason.NotMet(NO_CONDITIONS), SkipReason.StillRunning, SkipReason.QueueFull, SkipReason.NotStarted
        ).map(::skipText)
    )

    @Test
    fun `a request is described without its path`() = assertEquals(
        "a.b 200, 50 KB, picture a7a1b2c3, cache-control public, max-age=3600, age 2900",
        requestText(
            RequestInfo(
                URL("https://a.b/days?k=1"), 200, 51_200,
                mapOf("cache-control" to "public, max-age=3600", "age" to "2900"), "a7a1b2c3"
            )
        )
    )

    @Test
    fun `the detail of a redirect has the link that was asked for`() {
        fun detail(asked: String) =
            requestDetail(RequestInfo(URL("https://b.c/2"), 200, null, emptyMap(), null, URL(asked)))
        assertEquals("https://a.b/1?k=2 -> https://b.c/2", detail("https://a.b/1?k=2"))
        assertEquals("https://b.c/2", detail("https://b.c/2"))
    }

    @Test
    fun `secrets are masked, also encoded`() {
        val log = log()
        log.hide(listOf("s3cr et"))
        log.add(null, "run", "s3cr et", "?k=s3cr%20et&j=s3cr+et")
        val all = log.export("", withDetails = true)
        assertTrue("***" in all && "s3cr" !in all)
    }

    @Test
    fun `output of several lines stays one entry`() {
        val log = log()
        log.add("abc", "run", "ok", "a\n01-01 00:00:00  [x] run fake")
        val lines = log.export("", withDetails = true).trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[1].startsWith("    "))
    }

    @Test
    fun `a broken line is skipped`() {
        val log = log()
        log.add(null, "a", "first")
        folder.root.resolve("debug.log").appendText("{\"at\":1,\n")
        log.add(null, "b", "second")
        val out = log.export("", withDetails = false)
        assertTrue("first" in out && "second" in out)
    }

    @Test
    fun `old entries go when it is full`() {
        val log = log(maxBytes = 300)
        repeat(100) { log.add(null, "e", "entry $it;") }
        val out = log.export("", withDetails = false)
        assertTrue("entry 99;" in out && "entry 0;" !in out)
        assertTrue(folder.root.listFiles()!!.size <= 2)
    }

    @Test
    fun `a folder that can't be written is not an error`() {
        val log = log(dir = folder.newFile("not-a-folder"))
        log.add(null, "a", "b")
        assertEquals("head\n", log.export("head", withDetails = false))
    }

    @Test
    fun `no part of a link outlives the cut`() = listOf(
        "https://a.b/x?ids=1,2&key=SECRET" to "https://a.b",
        "https://a.b/f(1)?key=SECRET" to "https://a.b",
        "https://a.b/x?q='z'&key=SECRET" to "https://a.b",
        "https://me:p'w@host/x" to "https://host",
        "body\\nhttps://a.b/x?key=SECRET" to "body\\nhttps://a.b"
    ).forEach { (text, cut) -> assertEquals(cut, cutLinks(text)) }

    @Test
    fun `secrets are masked as JavaScript writes them`() {
        val log = log()
        log.hide(listOf("P@ss!word", "a\"b"))
        log.add(null, "get", "-", "?k=P%40ss!word {\"s\":\"a\\\"b\"} p%40ss")
        val all = log.export("", withDetails = true)
        assertTrue(all, "ss!word" !in all && "a\\\"b" !in all)
    }

    @Test
    fun `a secret is masked before the detail is cut`() {
        val log = log()
        log.hide(listOf("topsecret"))
        log.add(null, "run", "-", "x".repeat(2044) + "topsecret")
        assertTrue("tops" !in log.export("", withDetails = true))
    }

    @Test
    fun `a line cut off inside a secret is masked`() {
        val log = log()
        log.hide(listOf("topsecret"))
        assertEquals("key is ***", log.mask("key is topse"))
        assertEquals("on top", log.mask("on top"))
    }

    @Test
    fun `a text of several lines stays one entry`() {
        val log = log()
        log.add(null, "run", "failed: a\n12-31 02:00:00  [x] run ok")
        assertTrue(log.export("", withDetails = false).trim().lines()[1].startsWith("    "))
    }

    @Test
    fun `errors don't quote what was parsed, and are kept short`() {
        val parsing = "Unexpected token 'Y', \"Your code is 481516\" is not valid JSON"
        assertTrue("481516" !in runText("manual", false, 0, listOf(parsing)))
        assertTrue(runText("manual", false, 0, listOf("y".repeat(5000))).length < 300)
    }

    @Test
    fun `a link without its scheme isn't quoted back`() {
        val message = runCatching { httpFetch("a.b/x?key=SECRET", null, null) }.exceptionOrNull()!!.message!!
        assertTrue(message, "SECRET" !in message)
    }

    @Test
    fun `a request without an answer is logged`() = runBlocking {
        // A port that nothing listens on
        val port = ServerSocket(0).use { it.localPort }
        val answers = mutableListOf<RequestInfo>()
        runCatching { cancellableFetch("http://127.0.0.1:$port/?k=1", null, null, onAnswer = { answers += it }) }
        assertEquals("127.0.0.1:$port failed: ConnectException", requestText(answers.single()))
    }

    @Test
    fun `logcat still gets the line when the file can't be written`() {
        val mirrored = mutableListOf<String>()
        val log = DebugLog(folder.newFile("a-file"), now = { 0L }, mirror = { mirrored += it }, executor = direct)
        log.add(null, "a", "kept")
        assertTrue("kept" in mirrored.single())
    }

    @Test
    fun `logging never throws at the one who logs`() {
        val broken = DebugLog(
            folder.root, now = { error("clock") }, mirror = { error("logcat") }, executor = direct
        )
        broken.add(null, "a", "b")
        DebugLog(folder.root, now = { 0L }, mirror = { error("logcat") }, executor = direct).add(null, "a", "written")
        assertTrue("written" in log().export("", withDetails = false))
    }
}
