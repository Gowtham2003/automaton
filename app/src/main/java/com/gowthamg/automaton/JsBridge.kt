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
import java.util.BitSet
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
        const val MAX_ERROR = 500
        /** How many failures are held until the end of a run, to warn about the caught ones. */
        const val MAX_KEPT = 100
        /** Above the number of calls a script can make in its time. */
        const val MAX_ID = 1_000_000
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

    // Whether a failed call was caught only shows at the end: a script may attach its catch late.
    private val failed = mutableMapOf<Int, Failure>()
    private val uncaught = BitSet()
    /** Calls still out when the script gave up, which nothing was following. */
    private val abandoned = mutableSetOf<Int>()

    /** Whether the script said it was done, rather than the run being stopped. */
    private var finished = false
    private var closed = false
    private fun BitSet.add(id: Int) {
        if (id in 0 until MAX_ID) set(id)
    }

    fun bind(p: MessagePort) { port = p }

    /** Adds what became of the failed calls, so only once the run is over. */
    fun getLines(): List<OutputLine> {
        // The script has reported those that nothing caught, so the rest were caught if it got to finish
        val errors = output.lines().filter { it.isError }.mapTo(HashSet()) { it.text }
        failed.forEach { (id, failure) ->
            when {
                // Already said, as a generated script does for an action that failed
                id >= 0 && uncaught[id] || finished && failure.message in errors -> {}
                finished -> appendOutput("Warning: ${failure.method} failed: ${failure.message}")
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

    /** Ends the run. Messages that still arrive are ignored. */
    fun close() {
        closed = true
        calls.cancel()
    }

    fun forceComplete(errorMessage: String? = null) {
        if (errorMessage != null) appendError(errorMessage)
        done.complete(Unit)
    }

    override fun onMessage(message: Message) {
        if (closed) return
        // A script can post to the port itself, so a message may be anything
        val text = runCatching { message.getString() }.getOrNull()
        if (text != null && text.length > MAX_MESSAGE) return refuse(text, TOO_LONG)
        val request = runCatching {
            val json = JSONObject(text!!)
            Triple(json.getInt("id"), json.getString("method"), json.getJSONObject("args"))
        }.getOrNull() ?: return refuse(text.orEmpty(), "The script sent a message that Automaton can't read")
        val (id, method, args) = request

        when {
            method == "__done" -> finish(args)
            method == "__idle" -> reply(-1, JSONObject().put("idle", true))
            method == "__uncaught" -> uncaught.add(id)
            method == "__unhandled" -> {
                failed.remove(id)
                appendError(args.optString("message").cutTo(MAX_ERROR))
            }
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
                        // A cancelled call of a run that goes on still needs its answer
                        { if (it !is CancellationException || !done.isCompleted) fail(id, method, it) }
                    )
                }
            }
        }
    }

    private fun fail(id: Int, method: String, e: Throwable) {
        val message = (e.message ?: "$method() failed").cutTo(MAX_ERROR)
        // These fail the run whether or not the script catches them
        val recorded = e is PermissionDeniedException || e is LimitExceededException || e is UnknownFunctionException
        when {
            recorded || id in abandoned -> appendError(message)
            failed.size < MAX_KEPT -> failed[id] = Failure(method, message)
        }
        val answer = JSONObject().put("error", message).put("recorded", recorded)
        if (e is HttpStatusException) answer.put("response", e.response)
        reply(id, answer)
    }

    /** The script is done. What failed, or still will, of the calls it gave up on fails the run. */
    private fun finish(args: JSONObject) {
        finished = true
        args.optJSONArray("unanswered")?.let { ids ->
            for (i in 0 until minOf(ids.length(), MAX_KEPT)) {
                val id = ids.optInt(i, -1)
                abandoned.add(id)
                failed.remove(id)?.let { appendError(it.message) }
            }
        }
        done.complete(Unit)
    }

    private fun reply(id: Int, answer: JSONObject) {
        if (!closed) port.postMessage(Message.createStringMessage(answer.put("id", id).toString()))
    }

    /** It isn't read, but a call still gets an answer, or the script would wait for one until it times out. */
    private fun refuse(text: String, problem: String) {
        appendError(problem)
        CALL_ID.find(text.take(20))?.let {
            reply(it.groupValues[1].toInt(), JSONObject().put("error", problem).put("recorded", true))
        }
    }
}
