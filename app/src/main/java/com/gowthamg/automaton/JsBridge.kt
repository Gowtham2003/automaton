package com.gowthamg.automaton

import androidx.javascriptengine.Message
import androidx.javascriptengine.MessagePort
import androidx.javascriptengine.MessagePortClient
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

    fun bind(p: MessagePort) { port = p }

    fun getLines(): List<OutputLine> = output.lines()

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

        if (method == "__done") { done.complete(Unit); return }

        if (id == -1) { handleCommand(method, args); return }

        callScope.launch(Dispatchers.IO) {
            val result = runCatching { DISPATCHER.call(run, method, args) }
                .getOrElse {
                    if (it is CancellationException) throw it
                    // Scripts often ignore a returned error, so also record it and fail the run
                    if (it is PermissionDeniedException || it is LimitExceededException ||
                        it is UnknownFunctionException || DISPATCHER.failsRun(method)
                    ) {
                        withContext(Dispatchers.Main) { appendError(it.message.orEmpty()) }
                    }
                    JSONObject().put("error", it.message)
                }
            ensureActive()
            reply(id, result)
        }
    }

    private fun reply(id: Int, result: JSONObject) = port.postMessage(
        Message.createStringMessage(JSONObject().put("id", id).put("result", result).toString())
    )

    /** It isn't read, but a call still gets an answer, or the script would wait for one until it times out. */
    private fun refuseLongMessage(text: String) {
        appendError(TOO_LONG)
        CALL_ID.find(text.take(20))?.let { reply(it.groupValues[1].toInt(), JSONObject().put("error", TOO_LONG)) }
    }

    /** Nothing is returned to the script, so a problem is recorded and fails the run. */
    private fun handleCommand(method: String, args: JSONObject) = try {
        DISPATCHER.command(run, method, args)
    } catch (e: Exception) {
        appendError(e.message ?: "$method() failed")
    }
}
