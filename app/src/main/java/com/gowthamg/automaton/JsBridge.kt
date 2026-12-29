package com.gowthamg.automaton

import android.content.Context
import android.os.BatteryManager
import android.os.VibrationEffect
import android.widget.Toast
import androidx.javascriptengine.Message
import androidx.javascriptengine.MessagePort
import androidx.javascriptengine.MessagePortClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

class JsBridge(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onToast: ((String) -> Unit)? = null,
    private val onNotify: ((title: String, body: String) -> Unit)? = null,
    private val storageStore: StorageStore? = null,
    /** Null if the script isn't restricted. */
    private val permissions: Permissions? = null,
    private val actions: ScriptActions = ScriptActions(context, scope),
    private val onAlarm: ((title: String, body: String) -> Unit)? = null,
    private val onWidgetText: ((String) -> Unit)? = null,
    /** Takes a routine's ID or name, and throws if it can't be run. */
    private val onRunRoutine: ((String) -> Unit)? = null,
    /** Returns the button that was tapped, or null without an answer. */
    private val onAsk: (suspend (question: String, text: String, buttons: List<String>) -> String?)? = null,
    /** Returns the typed reply, or null without one. */
    private val onAskText: (suspend (question: String, text: String) -> String?)? = null
) : MessagePortClient {

    data class OutputLine(val text: String, val isError: Boolean)

    private companion object {
        /** Functions whose failure also fails the run when the script doesn't look at the result. */
        val FAILS_RUN = setOf("speak", "ask", "askText", "storageSet", "getNowPlaying")
    }

    private val output = ScriptOutput()
    private lateinit var port: MessagePort
    private val done = CompletableDeferred<Unit>()

    /** What the script is still waiting for. It stops with the run. */
    private val calls = SupervisorJob(scope.coroutineContext[Job])
    private val callScope = CoroutineScope(scope.coroutineContext + calls)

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
        val request = runCatching {
            val json = JSONObject(message.getString())
            Triple(json.getInt("id"), json.getString("method"), json.getJSONObject("args"))
        }.getOrNull() ?: return appendError("The script sent a message that Automaton can't read")
        val (id, method, args) = request

        if (method == "__done") { done.complete(Unit); return }

        if (id == -1) { handleCommand(method, args); return }

        callScope.launch(Dispatchers.IO) {
            val result = runCatching { dispatch(method, args) }
                .getOrElse {
                    if (it is CancellationException) throw it
                    // Scripts often ignore a returned error, so also record it and fail the run
                    if (it is PermissionDeniedException || method in FAILS_RUN) {
                        withContext(Dispatchers.Main) { appendError(it.message.orEmpty()) }
                    }
                    JSONObject().put("error", it.message)
                }
            ensureActive()
            port.postMessage(Message.createStringMessage(
                JSONObject().put("id", id).put("result", result).toString()
            ))
        }
    }

    private suspend fun dispatch(method: String, args: JSONObject): JSONObject = when (method) {
        "fetch"         -> cancellableFetch(args.getString("url"), args.optJSONObject("opts"), permissions)
        "getDeviceInfo" -> { permissions?.requireDeviceInfo(); doGetDeviceInfo() }
        "sleep"         -> {
            // Nothing is left to wait for once the script has ended, such as after losing a Promise.race
            if (withTimeoutOrNull(args.getLong("ms")) { done.await() } != null) throw CancellationException()
            JSONObject()
        }
        "speak"         -> {
            permissions?.requireSound("speak")
            withContext(Dispatchers.Main) { actions.speak(args.getString("text")) }
            JSONObject()
        }
        "ask"           -> {
            permissions?.requireNotify("ask")
            val answer = withContext(Dispatchers.Main) {
                val buttons = questionButtons(args.getJSONArray("buttons"))
                untilDone { onAsk?.invoke(args.getString("question"), args.getString("text"), buttons) }
            }
            JSONObject().put("answer", answer ?: JSONObject.NULL)
        }
        "askText"       -> {
            permissions?.requireNotify("askText")
            val answer = withContext(Dispatchers.Main) {
                untilDone { onAskText?.invoke(args.getString("question"), args.getString("text")) }
            }
            JSONObject().put("answer", answer ?: JSONObject.NULL)
        }
        "getNowPlaying" -> {
            permissions?.requireNowPlaying()
            val playing = withContext(Dispatchers.Main) { actions.nowPlaying() }
            JSONObject().put("nowPlaying", playing ?: JSONObject.NULL)
        }
        "storageGet"    -> JSONObject().put("value", storageStore?.get(args.getString("key")))
        "storageSet"    -> { storageStore?.set(args.getString("key"), args.getString("value")); JSONObject() }
        else            -> JSONObject().put("error", "Unknown method: $method")
    }

    /** Withdraws the question if the script ends without waiting for the answer. */
    private suspend fun untilDone(ask: suspend () -> String?): String? = coroutineScope {
        val answer = async { ask() }
        select {
            answer.onAwait { it }
            done.onAwait { answer.cancel(); null }
        }
    }

    /** Nothing is returned to the script, so a problem is recorded and fails the run. */
    private fun handleCommand(method: String, args: JSONObject) = try {
        runCommand(method, args)
    } catch (e: Exception) {
        appendError(e.message ?: "$method() failed")
    }

    private fun runCommand(method: String, args: JSONObject) {
        when (method) {
            "toast" -> {
                val msg = args.getString("msg")
                if (onToast != null) {
                    onToast.invoke(msg)
                } else {
                    scope.launch(Dispatchers.Main) {
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            "notify" -> {
                permissions?.requireNotify("notify")
                onNotify?.invoke(args.getString("title"), args.getString("body"))
            }
            "vibrate" -> context.vibrator().vibrate(
                VibrationEffect.createOneShot(args.getLong("ms"), VibrationEffect.DEFAULT_AMPLITUDE)
            )
            "alarm" -> {
                permissions?.requireSound("alarm")
                onAlarm?.invoke(args.getString("title"), args.getString("body"))
            }
            "mediaControl" -> {
                permissions?.requireSound("mediaControl")
                actions.mediaControl(args.getString("action"))
            }
            "setVolume" -> {
                permissions?.requireSound("setVolume")
                // Null if the script passed something that isn't a number
                actions.setVolume(args.optInt("percent", -1), args.getString("stream"))
            }
            "setSoundMode" -> {
                permissions?.requireSound("setSoundMode")
                actions.setSoundMode(args.getString("mode"))
            }
            "setDoNotDisturb" -> {
                permissions?.requireSound("setDoNotDisturb")
                actions.setDoNotDisturb(args.getBoolean("on"))
            }
            "setBrightness" -> {
                permissions?.requireDisplay("setBrightness")
                actions.setBrightness(args.opt("value"))
            }
            "setScreenTimeout" -> {
                permissions?.requireDisplay("setScreenTimeout")
                actions.setScreenTimeout(args.opt("seconds"))
            }
            "copyText" -> {
                permissions?.requireClipboard()
                actions.copyText(args.getString("text"))
            }
            "openUrl" -> {
                permissions?.requireOpen("openUrl")
                actions.openUrl(args.getString("url"))
            }
            "openApp" -> {
                permissions?.requireOpen("openApp")
                actions.openApp(args.getString("app"))
            }
            "runRoutine" -> {
                permissions?.refuseRunRoutine()
                onRunRoutine?.invoke(args.getString("routine"))
            }
            "torch" -> actions.torch(args.getBoolean("on"))
            "showOnWidget" -> {
                val text = args.getString("text")
                if (onWidgetText != null) onWidgetText.invoke(text) else appendOutput("On the widget: $text")
            }
        }
    }

    private fun doGetDeviceInfo(): JSONObject {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = networkTypeOf(cm.activeNetwork?.let { cm.getNetworkCapabilities(it) })
        return JSONObject().put("battery", battery).put("network", network)
    }
}
