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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

class JsBridge(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onToast: ((String) -> Unit)? = null,
    private val onNotify: ((title: String, body: String) -> Unit)? = null,
    private val storageStore: StorageStore? = null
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
                .getOrElse { JSONObject().put("error", it.message) }
            port.postMessage(Message.createStringMessage(
                JSONObject().put("id", id).put("result", result).toString()
            ))
        }
    }

    private suspend fun dispatch(method: String, args: JSONObject): JSONObject = when (method) {
        "fetch"         -> doFetch(args.getString("url"), args.optJSONObject("opts"))
        "getDeviceInfo" -> doGetDeviceInfo()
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
            "notify" -> onNotify?.invoke(args.getString("title"), args.getString("body"))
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

    private fun doFetch(url: String, opts: JSONObject?): JSONObject {
        val method = (opts?.optString("method", "GET") ?: "GET").uppercase()
        val requestBody = opts?.takeUnless { it.isNull("body") }?.get("body")?.toString()
        // HttpURLConnection would silently turn a GET with a body into a POST
        require(requestBody == null || (method != "GET" && method != "HEAD")) {
            "$method request cannot have a body"
        }

        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            // Same default as standard fetch; script headers below can override it
            if (requestBody != null) conn.setRequestProperty("Content-Type", "text/plain;charset=UTF-8")
            opts?.optJSONObject("headers")?.let { headers ->
                headers.keys().forEach { conn.setRequestProperty(it, headers.getString(it)) }
            }
            if (requestBody != null) {
                val bytes = requestBody.toByteArray()
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val code = conn.responseCode
            // errorStream is null when an error response has no body
            val body = (if (code < 400) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            JSONObject().put("status", code).put("ok", code in 200..299).put("body", body)
        } finally {
            conn.disconnect()
        }
    }

    private fun doGetDeviceInfo(): JSONObject {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val network = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)     == true -> "wifi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "cellular"
            else -> "none"
        }
        return JSONObject().put("battery", battery).put("network", network)
    }
}
