package com.gowthamg.automaton

import androidx.javascriptengine.Message
import androidx.javascriptengine.MessagePort
import androidx.javascriptengine.MessagePortClient
import com.gowthamg.automaton.script.HttpStatusException
import com.gowthamg.automaton.script.Dispatcher
import com.gowthamg.automaton.script.LimitExceededException
import com.gowthamg.automaton.script.Phone
import com.gowthamg.automaton.script.RunContext
import com.gowthamg.automaton.script.SCRIPT_FUNCTIONS
import com.gowthamg.automaton.script.ScriptStorage
import com.gowthamg.automaton.script.UnknownFunctionException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Carries messages between a run's script and its functions. Main-thread only, apart from the calls it starts. */
class JsBridge(
    private val scope: CoroutineScope,
    phone: Phone,
    storage: ScriptStorage?,
    /** Null if the script isn't restricted. */
    permissions: Permissions?
) : MessagePortClient {

    data class OutputLine(val text: String, val isError: Boolean)

    private companion object {
        val DISPATCHER = Dispatcher(SCRIPT_FUNCTIONS)

        const val MAX_MESSAGE = 10_000_000
        const val TOO_LONG = "The script sent a message over 10,000,000 characters"
        /** How a call's message starts, as the preamble writes it. */
        val CALL_ID = Regex("""^\{"id":(\d{1,9}),""")
    }

    private val output = ScriptOutput()
    private lateinit var port: MessagePort
    private val done = CompletableDeferred<Unit>()

    /** What the script is still waiting for. It stops with the run. */
    private val calls = SupervisorJob(scope.coroutineContext[Job])
    private val callScope = CoroutineScope(scope.coroutineContext + calls)

    private val run = RunContext(phone, permissions, storage, callScope, done, ::appendOutput)

    private class Failure(val method: String, val message: String)

    // What became of failed calls is only known at the end: a script may attach its catch late
    private val failed = mutableMapOf<Int, Failure>()
    private val handled = mutableSetOf<Int>()
    /** Errors that reached the end of the script, which prints them itself. */
    private val uncaught = mutableSetOf<Int>()

    fun bind(p: MessagePort) { port = p }

    /** Adds what became of the failed calls, so only once the run is over. */
    fun getLines(): List<OutputLine> {
        failed.forEach { (id, failure) ->
            when (id) {
                in uncaught -> {}
                in handled -> appendOutput("Warning: ${failure.method} failed: ${failure.message}")
                else -> appendError(failure.message)
            }
        }
        failed.clear()
        return output.lines()
    }

    fun appendOutput(text: String) { output.add(text, false) }
    fun appendError(text: String)  { output.add(text, true) }

    suspend fun awaitDone() = done.await()

    /** Returns once nothing the script has asked for is still going on. */
    suspend fun awaitCalls() {
        while (true) calls.children.toList().ifEmpty { return }.joinAll()
    }

    fun cancelCalls() = calls.cancel()

    fun forceComplete(errorMessage: String? = null) {
        if (errorMessage != null) appendError(errorMessage)
        done.complete(Unit)
    }

    override fun onMessage(message: Message) {
        // A script can post to the port itself, so a message may be anything
        val text = runCatching { message.getString() }.getOrNull()
        if (text != null && text.length > MAX_MESSAGE) return refuseLongMessage(text)
        val request = runCatching {
            val json = JSONObject(text!!)
            Triple(json.getInt("id"), json.getString("method"), json.getJSONObject("args"))
        }.getOrNull() ?: return appendError("The script sent a message that Automaton can't read")
        val (id, method, args) = request

        when {
            method == "__done" -> done.complete(Unit)
            method == "__handled" -> handled += id
            method == "__uncaught" -> uncaught += id
            // Commands run at once, on this thread, so that they happen in the order they were made
            DISPATCHER.isCommand(method) -> try {
                DISPATCHER.command(run, method, args)
                reply(id, JSONObject().put("result", JSONObject()))
            } catch (e: Exception) {
                fail(id, method, e)
            }
            else -> callScope.launch(Dispatchers.IO) {
                val result = runCatching { DISPATCHER.call(run, method, args) }
                ensureActive()
                withContext(Dispatchers.Main) {
                    result.fold(
                        { reply(id, JSONObject().put("result", it)) },
                        { if (it is CancellationException) throw it else fail(id, method, it) }
                    )
                }
            }
        }
    }

    private fun fail(id: Int, method: String, e: Throwable) {
        val message = e.message ?: "$method() failed"
        // These fail the run whether or not the script catches them
        val recorded = e is PermissionDeniedException || e is LimitExceededException || e is UnknownFunctionException
        if (recorded) appendError(message) else failed[id] = Failure(method, message)
        val answer = JSONObject().put("error", message).put("recorded", recorded)
        if (e is HttpStatusException) answer.put("response", e.response)
        reply(id, answer)
    }

    private fun reply(id: Int, answer: JSONObject) = port.postMessage(
        Message.createStringMessage(answer.put("id", id).toString())
    )

    /** It isn't read, but a call still gets an answer, or the script would wait for one until it times out. */
    private fun refuseLongMessage(text: String) {
        appendError(TOO_LONG)
        CALL_ID.find(text.take(20))?.let {
            reply(it.groupValues[1].toInt(), JSONObject().put("error", TOO_LONG).put("recorded", true))
        }
    }
}
