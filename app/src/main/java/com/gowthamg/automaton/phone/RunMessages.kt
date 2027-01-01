package com.gowthamg.automaton.phone

import com.gowthamg.automaton.script.MessagePhone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** One run's messages to the [host]: whose they are, and how long a question can wait. */
class RunMessages(
    private val host: RunHost,
    /** Whose storage the run has. Each routine has its own notification IDs. */
    private val owner: String,
    /** Whether the run follows something the user just did. */
    private val byUser: Boolean,
    /** How much longer the run can wait for an answer. */
    private val answerTimeMs: () -> Long,
    /** What the routine still has to wait for after a question, which comes out of the time for the answer. */
    private val waitsAfterAskMs: Long = 0,
    private val main: CoroutineContext = Dispatchers.Main
) : MessagePhone {

    override fun toast(text: String) = host.toast(text, byUser)

    override fun notify(title: String, body: String, id: String?, url: String?) =
        host.notify(title, body, id?.let(::tag), url)

    override fun removeNotification(id: String) = host.removeNotification(tag(id))

    private fun tag(id: String) = "$owner:$id"

    override fun alarm(title: String, body: String) = host.alarm(title, body)

    override suspend fun ask(question: String, text: String, buttons: List<String>): String? =
        withContext(main) { host.ask(question, text, buttons, answerTimeMs() - waitsAfterAskMs) }

    override suspend fun askText(question: String, text: String): String? =
        withContext(main) { host.askText(question, text, answerTimeMs()) }
}
