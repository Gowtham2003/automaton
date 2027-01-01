package com.gowthamg.automaton.script

import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.net.cancellableFetch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class ScriptFailuresTest {

    @Test
    fun syntaxMistakesAreReadFromTheSandboxError() {
        assertEquals(
            SyntaxMistake("Unexpected token '}'", "  })();"),
            syntaxMistake("Uncaught SyntaxError: Unexpected token '}'\n  })();  \n  ^")
        )
        assertNull(syntaxMistake("Uncaught TypeError: x is not a function"))
    }

    @Test
    fun onlyAScriptOfOneCodeActionIsABlock() {
        assertEquals("a();", blockCode(listOf(Action.RunCode("a();", "")).toScript()))
        assertNull(blockCode("a();"))
    }

    /** Stands in for the sandbox: the line "bad" is a mistake, and each } closes what is open. */
    private fun describe(code: String, withLine: Boolean = true) = runBlocking {
        describeMistake(code, withLine) { script ->
            var open = 0
            var mistake: SyntaxMistake? = null
            for (line in script.lines()) {
                if (line.trim() == "bad") mistake = SyntaxMistake("Bad", line)
                open += line.count { it == '{' }
                if (line.startsWith("}")) {
                    if (open == 0) mistake = SyntaxMistake("Unexpected token '}'", line)
                    open--
                }
                if (mistake != null) break
            }
            mistake ?: SyntaxMistake("Unexpected end of input", "").takeIf { open > 0 }
        }
    }

    @Test
    fun theLineInTheUsersCodeIsNamed() {
        assertNull(describe("a\nb"))
        assertEquals("Line 2: Bad\nbad", describe("a\n  bad\nc"))
        assertEquals("Line 2: Bad\nbad", describe("a\nbad\nbad"))
        assertEquals("Bad", describe("bad", withLine = false))
    }

    @Test
    fun theLineThatAutomatonAddsIsNeverShown() {
        assertEquals("Line 2: Unexpected token '}'\n}", describe("a\n}"))
        assertEquals("Unexpected end of input", describe("{\na"))
    }

    /** A server that takes one request and never answers. */
    private fun silentServer(block: (url: String) -> Unit) {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        var client: Socket? = null
        // Refuses further connections, as Java tries a request again when its connection is closed
        val accepting = thread { runCatching { client = server.accept(); server.close() } }
        try {
            block("http://127.0.0.1:${server.localPort}/")
        } finally {
            server.close()
            accepting.join()
            client?.close()
        }
    }

    @Test
    fun fetchHasATimeLimit() = silentServer { url ->
        val started = System.nanoTime()
        val result = runBlocking { runCatching { cancellableFetch(url, null, null, maxMs = 500) } }
        assertTrue(result.exceptionOrNull() is java.io.IOException)
        assertTrue(System.nanoTime() - started < 5_000_000_000)
    }

    @Test
    fun cancellingAFetchClosesItsConnection() = silentServer { url ->
        val started = System.nanoTime()
        runBlocking {
            val request = launch(Dispatchers.IO) { cancellableFetch(url, null, null) }
            delay(500)
            request.cancelAndJoin()
        }
        assertTrue(System.nanoTime() - started < 5_000_000_000)
    }
}
