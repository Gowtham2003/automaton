package com.gowthamg.automaton.script

import com.gowthamg.automaton.net.httpFetch
import com.gowthamg.automaton.store.StorageStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class LimitsTest {

    @Test
    fun outputThatFitsIsKeptAsItIs() {
        val output = ScriptOutput()
        output.add("one", false)
        output.add("two", true)
        assertEquals(listOf(JsBridge.OutputLine("one", false), JsBridge.OutputLine("two", true)), output.lines())
    }

    @Test
    fun longOutputIsCutOnce() {
        val output = ScriptOutput()
        repeat(100) { output.add("x".repeat(3000), false) }
        val lines = output.lines()
        assertTrue(lines.sumOf { it.text.length } < MAX_OUTPUT + 100)
        assertEquals("(the rest of the output wasn't kept)", lines.last().text)
    }

    @Test
    fun emptyLinesDontPileUp() {
        val output = ScriptOutput()
        repeat(MAX_OUTPUT * 2) { output.add("", false) }
        assertTrue(output.lines().size <= MAX_OUTPUT + 2)
    }

    @Test
    fun theFirstErrorIsKeptWhenOutputIsFull() {
        val output = ScriptOutput()
        output.add("x".repeat(MAX_OUTPUT * 2), false)
        output.add("broken", true)
        output.add("broken again", true)
        assertEquals(listOf("broken"), output.lines().filter { it.isError }.map { it.text })
    }

    @Test
    fun storageStopsAtItsLimit() {
        val big = "x".repeat(StorageStore.MAX_LENGTH)
        assertThrows(IllegalArgumentException::class.java) { StorageStore.storedWith(null, "a", big) }
    }

    @Test
    fun storageThatIsTooLongCanStillShrink() {
        val stored = """{"a":"${"x".repeat(StorageStore.MAX_LENGTH + 100)}"}"""
        assertEquals("""{"a":""}""", StorageStore.storedWith(stored, "a", ""))
    }

    @Test
    fun aResponseThatIsTooLargeIsRefused() {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    server.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        val out = socket.getOutputStream()
                        out.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".toByteArray())
                        val chunk = ByteArray(1024 * 1024)
                        repeat(6) { out.write(chunk) }
                    }
                }
            }
            val error = assertThrows(IllegalArgumentException::class.java) {
                httpFetch("http://127.0.0.1:${server.localPort}/", null, null)
            }
            assertEquals("The response is larger than 5 MB", error.message)
        }
    }
}
