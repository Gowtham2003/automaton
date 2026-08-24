package com.gowthamg.pulse

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.javascriptengine.Message
import androidx.javascriptengine.MessagePort
import androidx.javascriptengine.MessagePortClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val permissions: Permissions? = null
) : MessagePortClient {

    data class OutputLine(val text: String, val isError: Boolean)

    private val lines = mutableListOf<OutputLine>()
    private lateinit var port: MessagePort
    private val done = CompletableDeferred<Unit>()

    fun bind(p: MessagePort) { port = p }

    fun getLines(): List<OutputLine> = lines.toList()

    fun appendOutput(text: String) { lines.add(OutputLine(text, false)) }
    fun appendError(text: String)  { lines.add(OutputLine(text, true)) }

    suspend fun awaitDone() = done.await()

    fun forceComplete(errorMessage: String? = null) {
        if (errorMessage != null) appendError(errorMessage)
        done.complete(Unit)
    }

    override fun onMessage(message: Message) {
        val json = JSONObject(message.getString())
        val id = json.getInt("id")
        val method = json.getString("method")
        val args = json.getJSONObject("args")

        if (method == "__done") { done.complete(Unit); return }

        if (id == -1) { handleCommand(method, args); return }

        scope.launch(Dispatchers.IO) {
            val result = runCatching { dispatch(method, args) }
                .getOrElse {
                    // Scripts often ignore a returned error, so also record it and fail the run
                    if (it is PermissionDeniedException) {
                        withContext(Dispatchers.Main) { appendError(it.message.orEmpty()) }
                    }
                    JSONObject().put("error", it.message)
                }
            port.postMessage(Message.createStringMessage(
                JSONObject().put("id", id).put("result", result).toString()
            ))
        }
    }

    private suspend fun dispatch(method: String, args: JSONObject): JSONObject = when (method) {
        "fetch"         -> httpFetch(args.getString("url"), args.optJSONObject("opts"), permissions)
        "getDeviceInfo" -> { permissions?.requireDeviceInfo(); doGetDeviceInfo() }
        "sleep"         -> { delay(args.getLong("ms")); JSONObject() }
        "storageGet"    -> JSONObject().put("value", storageStore?.get(args.getString("key")))
        "storageSet"    -> { storageStore?.set(args.getString("key"), args.getString("value")); JSONObject() }
        else            -> JSONObject().put("error", "Unknown method: $method")
    }

    private fun handleCommand(method: String, args: JSONObject) {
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
            "notify" -> try {
                permissions?.requireNotify()
                onNotify?.invoke(args.getString("title"), args.getString("body"))
            } catch (e: PermissionDeniedException) {
                appendError(e.message.orEmpty())
            }
            "vibrate" -> scope.launch(Dispatchers.Main) {
                val ms = args.getLong("ms")
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                else
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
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
