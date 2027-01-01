package com.gowthamg.automaton.phone

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RunMessagesTest {

    private val seen = mutableListOf<String>()

    private val host = object : RunHost {
        override fun toast(text: String, byUser: Boolean) { seen.add("toast $text $byUser") }
        override fun notify(title: String, body: String, tag: String?, url: String?) { seen.add("notify $tag") }
        override fun removeNotification(tag: String) { seen.add("remove $tag") }
        override suspend fun ask(question: String, text: String, buttons: List<String>, maxMs: Long): String {
            seen.add("ask $maxMs")
            return buttons.first()
        }
        override suspend fun askText(question: String, text: String, maxMs: Long): String? {
            seen.add("askText $maxMs")
            return null
        }
    }

    private val messages = RunMessages(
        host, owner = "a", byUser = true, answerTimeMs = { 100_000 }, waitsAfterAskMs = 30_000,
        main = Dispatchers.Unconfined
    )

    @Test
    fun `each routine has its own notification IDs`() {
        messages.notify("Title", "Body", "id", null)
        messages.notify("Title", "Body", null, null)
        messages.removeNotification("id")
        assertEquals(listOf("notify a:id", "notify null", "remove a:id"), seen)
    }

    @Test
    fun `a toast says whether the user started the run`() {
        messages.toast("Hi")
        assertEquals(listOf("toast Hi true"), seen)
    }

    @Test
    fun `waits after a question come out of the time for its answer`() = runBlocking {
        assertEquals("Yes", messages.ask("?", "", listOf("Yes")))
        messages.askText("?", "")
        assertEquals(listOf("ask 70000", "askText 100000"), seen)
    }
}
