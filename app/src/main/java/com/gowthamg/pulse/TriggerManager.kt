package com.gowthamg.pulse

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import androidx.compose.runtime.mutableStateListOf
import androidx.javascriptengine.JavaScriptConsoleCallback
import androidx.javascriptengine.JavaScriptSandbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.Calendar

class TriggerManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val isAppForeground: () -> Boolean = { true },
    private val onToast: ((String) -> Unit)? = null,
    private val onNotify: ((title: String, body: String) -> Unit)? = null,
    private val onAutomationRan: ((name: String) -> Unit)? = null
) {
    val automations = mutableStateListOf<Automation>()
    val runLogs = mutableStateListOf<RunRecord>()

    private val store = AutomationStore(context)
    private val runLogStore = RunLogStore(context)

    // Network
    private var networkCallbackRegistered = false

    // Time: track automationId → last minute-timestamp fired (day-start + minute offset)
    private val timeFiredAt = mutableMapOf<String, Long>()
    private var timeCheckerJob: Job? = null

    // Battery: edge-detection — IDs whose condition is currently met (suppresses re-firing)
    private val batteryArmed = mutableSetOf<String>()
    private var batteryCheckerJob: Job? = null

    private var jsSandbox: JavaScriptSandbox? = null

    init {
        scope.launch {
            store.load().also { saved ->
                automations.addAll(saved)
                initBatteryArmedState()
                if (saved.isNotEmpty()) syncTriggers()
            }
            runLogs.addAll(runLogStore.load())
        }
    }

    // — Public API —

    fun add(automation: Automation) {
        automations.add(automation)
        initBatteryArmedStateFor(automation)
        syncTriggers()
        persist()
    }

    fun remove(id: String) {
        automations.removeIf { it.id == id }
        batteryArmed.remove(id)
        timeFiredAt.remove(id)
        syncTriggers()
        persist()
    }

    fun update(automation: Automation) {
        val index = automations.indexOfFirst { it.id == automation.id }
        if (index >= 0) {
            automations[index] = automation
            initBatteryArmedStateFor(automation)
        }
        syncTriggers()
        persist()
    }

    fun close() {
        if (networkCallbackRegistered) unregisterNetworkCallback()
        timeCheckerJob?.cancel()
        batteryCheckerJob?.cancel()
        jsSandbox?.close()
        jsSandbox = null
    }

    // — Trigger sync —

    private fun syncTriggers() {
        syncNetworkCallback()
        syncTimeChecker()
        syncBatteryChecker()
    }

    private fun syncNetworkCallback() {
        val needed = automations.any { it.enabled && it.trigger is Trigger.NetworkChange }
        if (needed && !networkCallbackRegistered) registerNetworkCallback()
        else if (!needed && networkCallbackRegistered) unregisterNetworkCallback()
    }

    private fun syncTimeChecker() {
        val needed = automations.any { it.enabled && it.trigger is Trigger.DailyTime }
        if (needed && timeCheckerJob?.isActive != true) {
            timeCheckerJob = scope.launch {
                while (true) {
                    delay(30_000L)
                    checkTimeTriggers()
                }
            }
        } else if (!needed) {
            timeCheckerJob?.cancel()
            timeCheckerJob = null
        }
    }

    private fun syncBatteryChecker() {
        val needed = automations.any { it.enabled && it.trigger is Trigger.BatteryLevel }
        if (needed && batteryCheckerJob?.isActive != true) {
            batteryCheckerJob = scope.launch {
                while (true) {
                    checkBatteryTriggers()
                    delay(60_000L)
                }
            }
        } else if (!needed) {
            batteryCheckerJob?.cancel()
            batteryCheckerJob = null
        }
    }

    // — Network trigger —

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = fireNetworkChange()
        override fun onLost(network: Network) {
            fireAll(Trigger.NetworkChange, JSONObject().put("type", "none").put("connected", false))
        }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
            fireNetworkChange()
    }

    private fun fireNetworkChange() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val type = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)     == true -> "wifi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "cellular"
            else -> "none"
        }
        fireAll(Trigger.NetworkChange, JSONObject().put("type", type).put("connected", type != "none"))
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.registerNetworkCallback(NetworkRequest.Builder().build(), networkCallback)
        networkCallbackRegistered = true
    }

    private fun unregisterNetworkCallback() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.unregisterNetworkCallback(networkCallback)
        networkCallbackRegistered = false
    }

    // — Time trigger —

    private fun checkTimeTriggers() {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)

        // Unique key per calendar day + time slot (prevents double-firing within the same minute)
        val dayStart = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0);      set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val slotKey = dayStart + (hour * 60L + minute) * 60_000L

        automations
            .filter { it.enabled && it.trigger is Trigger.DailyTime }
            .forEach { automation ->
                val t = automation.trigger as Trigger.DailyTime
                if (t.hour == hour && t.minute == minute && timeFiredAt[automation.id] != slotKey) {
                    timeFiredAt[automation.id] = slotKey
                    fireAutomation(automation, JSONObject().put("hour", hour).put("minute", minute))
                }
            }
    }

    // — Battery trigger —

    private fun initBatteryArmedState() {
        automations
            .filter { it.enabled && it.trigger is Trigger.BatteryLevel }
            .forEach { initBatteryArmedStateFor(it) }
    }

    private fun initBatteryArmedStateFor(automation: Automation) {
        val trigger = automation.trigger as? Trigger.BatteryLevel ?: return
        val level = batteryLevel()
        // Pre-arm without firing: if condition already met on load, don't fire on first check
        if (conditionMet(trigger, level)) batteryArmed.add(automation.id)
        else batteryArmed.remove(automation.id)
    }

    private fun checkBatteryTriggers() {
        val level = batteryLevel()
        automations
            .filter { it.enabled && it.trigger is Trigger.BatteryLevel }
            .forEach { automation ->
                val trigger = automation.trigger as Trigger.BatteryLevel
                val met = conditionMet(trigger, level)
                if (met && !batteryArmed.contains(automation.id)) {
                    batteryArmed.add(automation.id)
                    val data = JSONObject()
                        .put("level", level)
                        .put("threshold", trigger.threshold)
                        .put("condition", trigger.condition.label)
                    fireAutomation(automation, data)
                } else if (!met && batteryArmed.contains(automation.id)) {
                    batteryArmed.remove(automation.id)  // reset — fires again next time condition is met
                }
            }
    }

    private fun batteryLevel(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun conditionMet(trigger: Trigger.BatteryLevel, level: Int) = when (trigger.condition) {
        BatteryCondition.BELOW -> level < trigger.threshold
        BatteryCondition.ABOVE -> level > trigger.threshold
    }

    // — Firing —

    /** Fire all enabled automations matching a trigger type (used for network). */
    private fun fireAll(trigger: Trigger, data: JSONObject) {
        automations
            .filter { it.enabled && it.trigger == trigger }
            .forEach { fireAutomation(it, data) }
    }

    /** Fire a single automation with the given payload. */
    private fun fireAutomation(automation: Automation, data: JSONObject) {
        val contextJson = JSONObject()
            .put("event", automation.trigger.displayName)
            .put("data", data)
            .put("appForeground", isAppForeground())
        scope.launch {
            val lines = runScript(automation.script, contextJson)
            val success = lines.none { it.isError }
            val output = lines.joinToString("\n") {
                if (it.isError) "Error: ${it.text}" else it.text
            }
            val record = RunRecord(
                automationId   = automation.id,
                automationName = automation.name,
                triggeredAt    = System.currentTimeMillis(),
                success        = success,
                output         = output
            )
            runLogs.add(0, record)
            scope.launch { runLogStore.append(record) }
            onAutomationRan?.invoke(automation.name)
        }
    }

    // — JS execution —

    private suspend fun getOrCreateSandbox(): JavaScriptSandbox =
        jsSandbox ?: JavaScriptSandbox.createConnectedInstanceAsync(context).await()
            .also { jsSandbox = it }

    suspend fun runScript(
        userCode: String,
        contextJson: JSONObject? = null
    ): List<JsBridge.OutputLine> {
        val ctx = contextJson ?: JSONObject()
            .put("event", "manual")
            .put("data", JSONObject())
            .put("appForeground", isAppForeground())
        val contextPrefix = "var context = $ctx;\n"

        return try {
            val sandbox = getOrCreateSandbox()
            val isolate = sandbox.createIsolate()
            isolate.use {
                val bridge = JsBridge(context, scope, onToast, onNotify)

                if (!sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_MESSAGE_PORTS)) {
                    return@use errorLines("MessagePort not supported on this device")
                }

                val port = isolate.createMessageChannel("bridge", context.mainExecutor, bridge)
                bridge.bind(port)

                if (sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_CONSOLE_MESSAGING)) {
                    isolate.setConsoleCallback(context.mainExecutor) { msg ->
                        when (msg.level) {
                            JavaScriptConsoleCallback.ConsoleMessage.LEVEL_ERROR ->
                                bridge.appendError(msg.message)
                            JavaScriptConsoleCallback.ConsoleMessage.LEVEL_WARNING ->
                                bridge.appendOutput("Warn: " + msg.message)
                            else ->
                                bridge.appendOutput(msg.message)
                        }
                    }
                }

                val evalFuture = isolate.evaluateJavaScriptAsync(
                    contextPrefix + PREAMBLE_PREFIX + userCode + PREAMBLE_SUFFIX
                )

                val evalJob = scope.launch(Dispatchers.IO) {
                    runCatching { evalFuture.await() }
                        .onFailure { bridge.forceComplete(it.message) }
                }

                val timedOut = withTimeoutOrNull(5 * 60_000L) { bridge.awaitDone() } == null
                evalJob.cancel()
                port.close()

                if (timedOut) return@use errorLines("Script timed out after 5 minutes")

                val lines = bridge.getLines()
                lines.ifEmpty { listOf(JsBridge.OutputLine("(no output)", false)) }
            }
        } catch (e: Exception) {
            errorLines(e.message ?: "Unknown error")
        }
    }

    // — Persistence —

    private fun persist() {
        scope.launch { store.save(automations.toList()) }
    }

    private fun errorLines(msg: String) = listOf(JsBridge.OutputLine(msg, true))

    companion object {
        val PREAMBLE_PREFIX = """
(async () => {
    const __port = await android.getNamedPort("bridge");
    const __pending = {};
    let __nextId = 0;

    __port.onmessage = (event) => {
        const msg = JSON.parse(event.data);
        const resolve = __pending[msg.id];
        if (resolve) { resolve(msg.result); delete __pending[msg.id]; }
    };

    function __call(method, args) {
        return new Promise((resolve) => {
            const id = __nextId++;
            __pending[id] = resolve;
            __port.postMessage(JSON.stringify({ id, method, args }));
        });
    }

    async function fetch(url, opts)  { return __call('fetch', { url, opts: opts || {} }); }
    async function getDeviceInfo()   { return __call('getDeviceInfo', {}); }
    async function sleep(ms)         { return __call('sleep', { ms }); }
    function toast(msg)    { __port.postMessage(JSON.stringify({ id: -1, method: 'toast',   args: { msg: String(msg) } })); }
    function vibrate(ms)   { __port.postMessage(JSON.stringify({ id: -1, method: 'vibrate', args: { ms: ms || 300 } })); }
    function notify(title, body) { __port.postMessage(JSON.stringify({ id: -1, method: 'notify', args: { title: String(title), body: String(body) } })); }

    try {
        await (async () => {
""".trimIndent() + "\n"

        val PREAMBLE_SUFFIX = """
        })();
    } catch (e) {
        console.error(e.message || String(e));
    } finally {
        __port.postMessage(JSON.stringify({ id: -1, method: '__done', args: {} }));
    }
})();""".trimIndent()

        const val DEFAULT_EDITOR_CODE = """async function main() {
    var info = await getDeviceInfo();
    console.log('Battery:', info.battery + '%', '| Network:', info.network);
}
await main();"""
    }
}
