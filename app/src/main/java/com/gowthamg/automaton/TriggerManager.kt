package com.gowthamg.automaton

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.javascriptengine.EvaluationFailedException
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.IsolateTerminatedException
import androidx.javascriptengine.JavaScriptConsoleCallback
import androidx.javascriptengine.JavaScriptIsolate
import androidx.javascriptengine.JavaScriptSandbox
import androidx.javascriptengine.MemoryLimitExceededException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.security.GeneralSecurityException

/** Not thread-safe: call from the main thread, and pass a main-thread [scope]. */
class TriggerManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val isAppForeground: () -> Boolean = { true },
    /** `byUser` if it's about something the user just did, so they should see it even outside the app. */
    private val onToast: ((msg: String, byUser: Boolean) -> Unit)? = null,
    private val onNotify: ((title: String, body: String) -> Unit)? = null,
    private val onAutomationRan: ((name: String) -> Unit)? = null,
    private val onAlarm: ((title: String, body: String) -> Unit)? = null,
    private val onAsk: (suspend (question: String, text: String, buttons: List<String>, maxMs: Long) -> String?)? = null,
    private val onAskText: (suspend (question: String, text: String, maxMs: Long) -> String?)? = null
) {
    val automations = mutableStateListOf<Automation>()
    val runLogs = mutableStateListOf<RunRecord>()

    /** The automations with a run in progress, by ID. */
    val runningIds = mutableStateListOf<String>()

    /** One routine's runs take turns, since two at once would lose each other's changes to storage. */
    private val runQueue = RunQueue(MAX_WAITING_RUNS)

    // Kept here so that a run and its output survive leaving the Playground
    var playgroundOutput by mutableStateOf(emptyList<JsBridge.OutputLine>())
        private set
    var isPlaygroundRunning by mutableStateOf(false)
        private set

    private val store = AutomationStore(context)
    private val runLogStore = RunLogStore(context)
    private val widgetTextStore = WidgetTextStore(context)
    private val skipStore = SkipStore(context)

    /** The latest time each automation was triggered and not run, by its ID. */
    var skips by mutableStateOf(emptyMap<String, Skip>())
        private set
    private val secretBox = SecretBox()
    private val actions = ScriptActions(context, scope)

    /** By automation ID; empty if a script removed its text. */
    private var widgetTexts = emptyMap<String, String>()
    private var isLoaded = false

    // Network: null while the callback isn't registered
    private var networkChanges: ChangeDetector<String>? = null
    private var latestNetworkType = ""
    private var networkSettleJob: Job? = null

    // Wi-Fi: null while no enabled automation needs it
    private var wifiCallback: WifiCallback? = null
    private var latestWifi: String? = null
    private var wifiSettleJob: Job? = null

    /** The time each automation's alarm is set for, by ID. Saved, since the alarm outlives the process. */
    private val alarms = Alarms(context)

    private val batteryEdges = EdgeDetector()
    private var batteryReceiverRegistered = false

    // Charger: null while no enabled automation needs it
    private var chargerChanges: ChangeDetector<Boolean>? = null
    private var latestPluggedIn = false
    private var chargerSettleJob: Job? = null

    private var screenReceiverRegistered = false

    // Headphones: null while the callback isn't registered
    private var headphoneChanges: ChangeDetector<Boolean>? = null
    private var latestHeadphones = false
    private var headphoneSettleJob: Job? = null

    // Bluetooth: null while the receiver isn't registered
    private var bluetoothTracker: BluetoothTracker? = null
    private val bluetoothSettleJobs = mutableMapOf<String, Job>()

    // The library allows one sandbox per process, so creating it must be serialized
    private val sandboxMutex = Mutex()
    private var jsSandbox: JavaScriptSandbox? = null

    private val loading: Job

    init {
        loading = scope.launch {
            val saved = store.load()
            // Unreadable automations get their copy too. If some are unknown, the shared data has to stay
            store.savedIds()?.let { StorageStore.migrateShared(context, it + StorageStore.EDITOR) }
            automations.addAll(saved)
            automations.forEach { primeBattery(it) }
            if (saved.isNotEmpty()) syncTriggers() else syncNotifications()
            // An automation may already have run and logged while this was loading
            val known = runLogs.map { it.id }.toSet()
            runLogs.addAll(runLogStore.load().filter { it.id !in known })
            widgetTexts = widgetTextStore.load() + widgetTexts
            skips = skipStore.load() + skips
            isLoaded = true
            publishStates()
        }
    }

    // — Public API —

    fun add(automation: Automation) {
        automations.add(automation)
        primeBattery(automation)
        syncTriggers()
        persist()
    }

    fun remove(id: String) {
        val automation = automations.firstOrNull { it.id == id } ?: return
        alarms.cancel(automation)
        forgetBattery(automation)
        automations.remove(automation)
        syncTriggers()
        persist()
        widgetTexts = widgetTexts - id
        setSkip(id, null)
        scope.launch {
            StorageStore(context, id).clear()
            widgetTextStore.set(id, "")
        }
    }

    fun update(automation: Automation) {
        val index = automations.indexOfFirst { it.id == automation.id }
        if (index >= 0) {
            val old = automations[index]
            // Its reason may no longer apply
            if (old.triggers != automation.triggers || old.conditions != automation.conditions) setSkip(automation.id, null)
            forgetBattery(old)
            automations[index] = automation
            primeBattery(automation)
        }
        syncTriggers()
        persist()
    }

    /**
     * Adds or updates an automation, adding [secrets] (unencrypted, by setting key) to its settings.
     */
    fun save(automation: Automation, secrets: Map<String, String> = emptyMap()) {
        fun apply(updated: Automation) =
            if (automations.any { it.id == updated.id }) update(updated) else add(updated)

        if (secrets.isEmpty()) return apply(automation)
        scope.launch {
            try {
                val encrypted = withContext(Dispatchers.IO) { secrets.mapValues { secretBox.encrypt(it.value) } }
                apply(automation.copy(settingValues = automation.settingValues + encrypted))
            } catch (e: GeneralSecurityException) {
                onToast?.invoke("Couldn't save: ${e.message}", true)
            }
        }
    }

    suspend fun createBackup(): Backup {
        loading.join()
        val saved = automations.toList()
        val storage = saved.associate { it.id to StorageStore(context, it.id).getAll() }.filterValues { it.isNotEmpty() }
        return Backup(System.currentTimeMillis(), saved, storage)
    }

    /** Adds the automations in [backup], replacing those that are already here. Others stay as they are. */
    suspend fun restore(backup: Backup) {
        // On this scope, so that leaving or rotating the screen doesn't stop it halfway
        scope.async {
            loading.join()
            backup.automations.forEach { saved ->
                val restored = saved.restoredOver(automations.replacedBy(saved))
                // First, since a trigger may run it as soon as it is added
                StorageStore(context, restored.id).replaceAll(backup.storage[saved.id].orEmpty())
                save(restored)
            }
        }.await()
    }

    /** Works for disabled automations too. */
    fun runNow(automation: Automation) = fireAutomation(automation, EVENT_MANUAL, JSONObject())

    /** For a tap outside the app: doesn't run the automation if it is turned off or already running. */
    fun runById(id: String) {
        launchAwake(LOAD_WAKE_MS) {
            val automation = find(id)
            when {
                automation == null -> onToast?.invoke("This routine was deleted", true)
                !automation.enabled -> onToast?.invoke("${automation.name} is turned off", true)
                !runQueue.isBusy(id) -> runNow(automation)
            }
        }
    }

    /** Unlike [runById], this also waits for an earlier run to end and then runs, since each share is different. */
    fun runShared(id: String, text: String, title: String) {
        launchAwake(LOAD_WAKE_MS) {
            val automation = find(id)?.takeIf { it.takesShares } ?: return@launchAwake
            fireAutomation(automation, Trigger.Share.displayName, sharedData(text, title))
        }
    }

    /** Runs every automation for an NFC tag the user tapped. */
    fun runForTag(tagId: String) {
        launchAwake(LOAD_WAKE_MS) {
            loading.join()
            val matches = automations.mapNotNull { a -> a.nfcTrigger(tagId)?.let { a to it } }
            // Automaton took the tag from Android, so say why nothing happens
            if (matches.isEmpty()) onToast?.invoke("No routine uses this NFC tag", true)
            matches.filter { (automation) -> !runQueue.isBusy(automation.id) }.forEach { (automation, trigger) ->
                fireAutomation(automation, trigger.displayName, JSONObject().put("tag", trigger.name))
            }
        }
    }

    /** Call once after the phone started. */
    fun phoneStarted() {
        launchAwake(LOAD_WAKE_MS) {
            loading.join()
            fireAll(Trigger.PhoneStart, JSONObject())
        }
    }

    /** The service may have just been created and not finished loading, so this falls back to the store. */
    private suspend fun find(id: String): Automation? =
        automations.firstOrNull { it.id == id } ?: store.load().firstOrNull { it.id == id }

    /** Assigns a Quick Settings tile and returns its slot, or null if they are all in use. */
    fun addTile(automation: Automation): Int? {
        val slot = automation.tileSlot ?: freeTileSlot(automations) ?: return null
        update(automation.copy(tileSlot = slot))
        return slot
    }

    fun removeTile(automation: Automation) = update(automation.copy(tileSlot = null))

    fun runInPlayground(code: String) {
        if (isPlaygroundRunning) return
        isPlaygroundRunning = true
        launchAwake(SCRIPT_TIMEOUT_MS + LOAD_WAKE_MS) {
            try {
                playgroundOutput = runScript(code)
            } finally {
                isPlaygroundRunning = false
            }
        }
    }

    /** Does [actions] straight away, with sample values from the trigger. */
    fun tryActions(actions: List<Action>, onDone: (List<JsBridge.OutputLine>) -> Unit) {
        val data = JSONObject()
            .put("app", "App").put("title", "Title").put("text", "Text").put("url", "https://example.com")
        val contextJson = JSONObject()
            .put("event", EVENT_MANUAL)
            .put("data", data)
            .put("settings", JSONObject())
            .put("appForeground", isAppForeground())
        launchAwake(SCRIPT_TIMEOUT_MS + LOAD_WAKE_MS) {
            val cleaned = actions.cleaned()
            onDone(runScript(cleaned.toScript(), contextJson, actions = cleaned))
        }
    }

    /** What keeps [script] from being JavaScript, or null. It is only read, not run. Null too if that isn't possible. */
    suspend fun syntaxProblem(script: String): String? {
        // Line numbers would mean nothing in what several actions generate
        val problem = findMistake(script, withLine = false) ?: return null
        return blockCode(script)?.let { findMistake(it, withLine = true) } ?: problem
    }

    private suspend fun findMistake(code: String, withLine: Boolean): String? = try {
        withTimeoutOrNull(SYNTAX_TIMEOUT_MS) {
            openIsolate().second.use { isolate ->
                describeMistake(code, withLine) { script ->
                    try {
                        isolate.evaluateJavaScriptAsync(script).await()
                        null
                    } catch (e: EvaluationFailedException) {
                        syntaxMistake(e.message.orEmpty())
                    }
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** What to show when the sandbox couldn't run [code] to its end. Never shows the code Automaton puts around it. */
    private suspend fun failureText(error: Throwable, code: String, actions: List<Action>?): String {
        val message = error.message.orEmpty()
        val syntax = syntaxMistake(message)
        return when {
            error is MemoryLimitExceededException -> "The script used more than $MAX_HEAP_MB MB of memory"
            error is IsolateTerminatedException -> "The JavaScript sandbox stopped while the script was running"
            syntax != null -> {
                val found = if (actions == null) findMistake(code, withLine = true)
                else actions.filterIsInstance<Action.RunCode>()
                    .firstNotNullOfOrNull { syntaxProblem(listOf(it).toScript()) }
                "Mistake in the code: ${found ?: syntax.message}"
            }
            else -> message.lineSequence().first().ifEmpty { "Unknown error" }
        }
    }

    fun close() {
        RunStates.current.value = null
        NotificationListener.pause()
        if (networkChanges != null) unregisterNetworkCallback()
        unregisterWifiCallback()
        if (batteryReceiverRegistered) unregisterBatteryReceiver()
        if (screenReceiverRegistered) unregisterScreenReceiver()
        chargerSettleJob?.cancel()
        if (headphoneChanges != null) unregisterHeadphones()
        if (bluetoothTracker != null) unregisterBluetooth()
        jsSandbox?.close()
        jsSandbox = null
    }

    // — Trigger sync —

    private fun syncTriggers() {
        syncNetworkCallback()
        syncWifiCallback()
        syncAlarms()
        syncCharger()
        syncBatteryReceiver()
        syncScreenReceiver()
        syncHeadphones()
        syncBluetooth()
        syncNotifications()
        Tiles.enableOnly(context, automations.mapNotNull { it.tileSlot }.toSet())
        ShareActivity.offer(context, automations.any { it.takesShares })
        NfcActivity.offer(context, automations.any { a ->
            a.enabled && a.triggers.any { it is Trigger.Nfc && it.tagId.isNotEmpty() }
        })
        Shortcuts.sync(context, automations)
        publishStates()
    }

    /** Shows the current state in tiles and widgets. */
    private fun publishStates() {
        if (isLoaded) RunStates.current.value = runStates(automations, runningIds, runLogs, widgetTexts)
    }

    private fun showOnWidget(automationId: String, text: String) {
        // It may have been deleted during the run
        if (isLoaded && automations.none { it.id == automationId }) return
        val clean = cleanWidgetText(text)
        widgetTexts = widgetTexts + (automationId to clean)
        publishStates()
        scope.launch { widgetTextStore.set(automationId, clean) }
    }

    private fun syncNetworkCallback() {
        val needed = automations.any { it.enabled && Trigger.NetworkChange in it.triggers }
        if (needed && networkChanges == null) registerNetworkCallback()
        else if (!needed && networkChanges != null) unregisterNetworkCallback()
    }

    private fun syncWifiCallback() {
        val using = automations.filter { it.enabled && it.usesWifi }
        // Reading names counts as using the location, so only do it for automations that need one
        val readNames = using.any { it.usesWifiNames }
        if (using.isNotEmpty() && wifiCallback?.readNames == readNames) return
        unregisterWifiCallback()
        if (using.isNotEmpty()) registerWifiCallback(readNames)
    }

    /** Call when Wi-Fi names may have become readable. */
    fun restartWifi() {
        unregisterWifiCallback()
        syncWifiCallback()
    }

    /** Also called when the clock, time zone or exact-alarm permission may have changed. */
    fun syncAlarms() {
        automations.forEach { automation ->
            val overdue = alarms.timeSet(automation.id)?.takeIf { automation.enabled }
                ?.let { overdueTrigger(automation.triggers, it, System.currentTimeMillis()) }
            // First, so that the overdue alarm is ignored if it arrives after all
            alarms.schedule(automation)
            if (overdue != null) fireTimed(automation, overdue)
        }
    }

    fun fireAlarmById(id: String) {
        launchAwake(LOAD_WAKE_MS) {
            val automation = find(id)
            if (automation == null || !automation.enabled) return@launchAwake
            val now = System.currentTimeMillis()
            // MIUI can deliver an alarm minutes early. It is also "early" if syncAlarms already ran it as overdue.
            val isEarly = (alarms.timeSet(id) ?: now) > now
            alarms.schedule(automation)
            if (!isEarly) dueTrigger(automation.triggers, now)?.let { fireTimed(automation, it) }
        }
    }

    private fun fireTimed(automation: Automation, trigger: Trigger) {
        val data = JSONObject()
        when (trigger) {
            is Trigger.DailyTime -> data.put("hour", trigger.hour).put("minute", trigger.minute)
            is Trigger.Interval -> data.put("minutes", trigger.minutes)
            else -> {}
        }
        val scheduledAt = lastOccurrence(trigger, System.currentTimeMillis())
        fireAutomation(automation, trigger.displayName, data, scheduledAt)
    }

    private fun syncCharger() {
        val needed = automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Charger } }
        if (needed && chargerChanges == null) {
            // Registering the receiver reports the current state straight away; that isn't a change
            latestPluggedIn = isPluggedIn()
            chargerChanges = ChangeDetector(latestPluggedIn)
        } else if (!needed) {
            chargerSettleJob?.cancel()
            chargerChanges = null
        }
    }

    /** The charger trigger uses the same broadcast. */
    private fun syncBatteryReceiver() {
        val needed = chargerChanges != null ||
            automations.any { a -> a.enabled && a.triggers.any { it is Trigger.BatteryLevel } }
        if (needed && !batteryReceiverRegistered) registerBatteryReceiver()
        else if (!needed && batteryReceiverRegistered) unregisterBatteryReceiver()
    }

    private fun syncScreenReceiver() {
        val needed = automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Screen } }
        if (needed && !screenReceiverRegistered) registerScreenReceiver()
        else if (!needed && screenReceiverRegistered) unregisterScreenReceiver()
    }

    private fun syncHeadphones() {
        val needed = automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Headphones } }
        if (needed && headphoneChanges == null) registerHeadphones()
        else if (!needed && headphoneChanges != null) unregisterHeadphones()
    }

    private fun syncBluetooth() {
        val needed = automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Bluetooth } }
        if (needed && bluetoothTracker == null) registerBluetooth()
        else if (!needed && bluetoothTracker != null) unregisterBluetooth()
    }

    // — Notification trigger —

    private fun syncNotifications() {
        val needed = automations.any { it.enabled && it.readsNotifications }
        NotificationListener.listen(context, if (needed) ::onNotification else null)
    }

    private fun onNotification(shown: ShownNotification) {
        automations.filter { it.enabled }.forEach { automation ->
            val trigger = automation.triggers.filterIsInstance<Trigger.AppNotification>()
                .firstOrNull { it.isFor(shown) } ?: return@forEach
            val data = notificationData(shown, context.appLabel(shown.app) ?: shown.app, automation.permissions)
            fireAutomation(automation, trigger.displayName, data)
        }
    }

    // — Network trigger —

    // Tracks the default network. onCapabilitiesChanged always follows onAvailable, and also
    // fires for every signal or bandwidth change, hence the comparison in onNetworkType.
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) = onNetworkType(networkTypeOf(null))
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
            onNetworkType(networkTypeOf(caps))
    }

    /** Waits for the network to settle, so a Wi-Fi to cellular handover fires once with the final type. */
    private fun onNetworkType(type: String) {
        if (type == latestNetworkType) return
        latestNetworkType = type
        networkSettleJob?.cancel()
        networkSettleJob = launchAwake(NETWORK_SETTLE_MS + LOAD_WAKE_MS) {
            delay(NETWORK_SETTLE_MS)
            if (networkChanges?.update(type) == true) {
                fireAll(Trigger.NetworkChange, JSONObject().put("type", type).put("connected", type != "none"))
            }
        }
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        // Registering reports the current network straight away; that isn't a change
        latestNetworkType = networkTypeOf(cm.activeNetwork?.let { cm.getNetworkCapabilities(it) })
        networkChanges = ChangeDetector(latestNetworkType)
        cm.registerDefaultNetworkCallback(networkCallback, Handler(Looper.getMainLooper()))
    }

    private fun unregisterNetworkCallback() {
        context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        networkSettleJob?.cancel()
        networkChanges = null
    }

    // — Wi-Fi trigger —

    /** Follows Wi-Fi itself, since the default network may be a VPN or mobile data. */
    private inner class WifiCallback : ConnectivityManager.NetworkCallback {
        val readNames: Boolean
        val tracker = WifiTracker()
        private var current: Network? = null

        constructor(readNames: Boolean) : super() {
            this.readNames = readNames
        }

        @RequiresApi(Build.VERSION_CODES.S)
        constructor(readNames: Boolean, flags: Int) : super(flags) {
            this.readNames = readNames
        }

        override fun onAvailable(network: Network) {
            current = network
        }

        // Follows onAvailable
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (network == current) onWifi(if (readNames) readName(caps) else WifiTracker.UNREADABLE)
        }

        override fun onLost(network: Network) {
            // The next network may already have replaced this one
            if (network != current) return
            current = null
            onWifi(null)
        }
    }

    private fun readName(caps: NetworkCapabilities): String {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            caps.transportInfo as? WifiInfo
        } else {
            @Suppress("DEPRECATION")
            context.applicationContext.getSystemService(WifiManager::class.java).connectionInfo
        }
        return ssidName(info?.ssid)
    }

    private fun onWifi(ssid: String?) {
        if (ssid == latestWifi) return
        latestWifi = ssid
        settleWifi()
    }

    private fun settleWifi() {
        wifiSettleJob?.cancel()
        wifiSettleJob = launchAwake(NETWORK_SETTLE_MS + LOAD_WAKE_MS) {
            delay(NETWORK_SETTLE_MS)
            wifiCallback?.tracker?.update(latestWifi)?.forEach {
                fireAll(it, JSONObject().put("ssid", it.ssid).put("connected", it.connected))
            }
        }
    }

    private fun registerWifiCallback(readNames: Boolean) {
        val callback = if (readNames && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            WifiCallback(readNames, ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO)
        } else {
            WifiCallback(readNames)
        }
        wifiCallback = callback
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        context.getSystemService(ConnectivityManager::class.java)
            .registerNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
        // The first settled reading only sets the starting point. Nothing is reported without Wi-Fi.
        latestWifi = null
        settleWifi()
    }

    private fun unregisterWifiCallback() {
        wifiSettleJob?.cancel()
        wifiCallback?.let { context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) }
        wifiCallback = null
    }

    // — Battery and charger triggers —

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            intent.batteryLevel()?.let { checkBatteryTriggers(it) }
            if (chargerChanges != null) onPluggedIn(intent.isPluggedIn())
        }
    }

    private fun registerBatteryReceiver() {
        context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        batteryReceiverRegistered = true
    }

    private fun unregisterBatteryReceiver() {
        context.unregisterReceiver(batteryReceiver)
        batteryReceiverRegistered = false
    }

    /** If the condition already holds when an automation is loaded or edited, don't fire for it. */
    private fun primeBattery(automation: Automation) {
        automation.triggers.filterIsInstance<Trigger.BatteryLevel>().forEach {
            batteryEdges.prime(batteryKey(automation, it), it.isMet(batteryLevel()))
        }
    }

    private fun forgetBattery(automation: Automation) {
        automation.triggers.filterIsInstance<Trigger.BatteryLevel>().forEach {
            batteryEdges.remove(batteryKey(automation, it))
        }
    }

    private fun batteryKey(automation: Automation, trigger: Trigger.BatteryLevel) =
        "${automation.id}/${trigger.condition}/${trigger.threshold}"

    private fun checkBatteryTriggers(level: Int) {
        automations.filter { it.enabled }.forEach { automation ->
            automation.triggers.filterIsInstance<Trigger.BatteryLevel>().forEach { trigger ->
                if (batteryEdges.update(batteryKey(automation, trigger), trigger.isMet(level))) {
                    val data = JSONObject()
                        .put("level", level)
                        .put("threshold", trigger.threshold)
                        .put("condition", trigger.condition.label)
                    fireAutomation(automation, trigger.displayName, data)
                }
            }
        }
    }

    /** What the last broadcast said, so that conditions agree with the triggers. */
    private fun batteryStatus(): Intent? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    private fun batteryLevel(): Int = batteryStatus()?.batteryLevel()
        ?: context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    /** In percent, or null if the broadcast doesn't say. */
    private fun Intent.batteryLevel(): Int? {
        val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) level * 100 / scale else null
    }

    /** Waits for the connection to settle, since a loose plug or fast charging can drop it briefly. */
    private fun onPluggedIn(pluggedIn: Boolean) {
        if (pluggedIn == latestPluggedIn) return
        latestPluggedIn = pluggedIn
        chargerSettleJob?.cancel()
        chargerSettleJob = launchAwake(CHARGER_SETTLE_MS + LOAD_WAKE_MS) {
            delay(CHARGER_SETTLE_MS)
            if (chargerChanges?.update(pluggedIn) == true) {
                fireAll(
                    Trigger.Charger(pluggedIn),
                    JSONObject().put("connected", pluggedIn).put("level", batteryLevel())
                )
            }
        }
    }

    private fun isPluggedIn(): Boolean = batteryStatus()?.isPluggedIn() == true

    /** Any power source counts, even if the battery is full and not charging. */
    private fun Intent.isPluggedIn() = getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0

    // — Screen trigger —

    /** These can't be declared in the manifest. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = when (intent.action) {
                Intent.ACTION_SCREEN_ON -> ScreenState.ON
                Intent.ACTION_SCREEN_OFF -> ScreenState.OFF
                Intent.ACTION_USER_PRESENT -> ScreenState.UNLOCKED
                else -> return
            }
            fireAll(Trigger.Screen(state), JSONObject())
        }
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // Exported, since the unlock is sent by System UI rather than the system itself
        ContextCompat.registerReceiver(context, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        context.unregisterReceiver(screenReceiver)
        screenReceiverRegistered = false
    }

    // — Headphones trigger —

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = onHeadphones(hasHeadphones())
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = onHeadphones(hasHeadphones())
    }

    private fun hasHeadphones() = context.getSystemService(AudioManager::class.java)
        .getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONE_TYPES }

    /** Waits, since Bluetooth headphones can drop out briefly while they connect. */
    private fun onHeadphones(connected: Boolean) {
        if (connected == latestHeadphones) return
        latestHeadphones = connected
        headphoneSettleJob?.cancel()
        headphoneSettleJob = launchAwake(HEADPHONES_SETTLE_MS + LOAD_WAKE_MS) {
            delay(HEADPHONES_SETTLE_MS)
            if (headphoneChanges?.update(connected) == true) {
                fireAll(Trigger.Headphones(connected), JSONObject().put("connected", connected))
            }
        }
    }

    private fun registerHeadphones() {
        // Registering reports what is already connected; that isn't a change
        latestHeadphones = hasHeadphones()
        headphoneChanges = ChangeDetector(latestHeadphones)
        context.getSystemService(AudioManager::class.java)
            .registerAudioDeviceCallback(audioCallback, Handler(Looper.getMainLooper()))
    }

    private fun unregisterHeadphones() {
        context.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCallback)
        headphoneSettleJob?.cancel()
        headphoneChanges = null
    }

    // — Bluetooth trigger —

    /** Android 12+ only delivers these with [Access.BLUETOOTH], which it checks each time. */
    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_OFF) {
                    bluetoothTracker?.recordAllGone()?.forEach { settleBluetooth(it) }
                }
                return
            }
            val address = IntentCompat
                .getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)?.address ?: return
            // Missing before Android 13
            val transport = intent.getIntExtra(EXTRA_TRANSPORT, 0)
            bluetoothTracker?.record(address, transport, intent.action == BluetoothDevice.ACTION_ACL_CONNECTED)
            settleBluetooth(address)
        }
    }

    private fun settleBluetooth(address: String) {
        bluetoothSettleJobs[address]?.cancel()
        bluetoothSettleJobs[address] = launchAwake(HEADPHONES_SETTLE_MS + LOAD_WAKE_MS) {
            delay(HEADPHONES_SETTLE_MS)
            val connected = bluetoothTracker?.settle(address) ?: return@launchAwake
            automations.filter { it.enabled }.forEach { automation ->
                // Once, even if it is also for any device
                val trigger = automation.triggers.filterIsInstance<Trigger.Bluetooth>()
                    .filter { it.isFor(address, connected) }.maxByOrNull { it.address } ?: return@forEach
                val data = JSONObject().put("name", trigger.name).put("connected", connected)
                fireAutomation(automation, trigger.displayName, data)
            }
        }
    }

    private fun registerBluetooth() {
        bluetoothTracker = BluetoothTracker()
        context.registerReceiver(bluetoothReceiver, IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        })
    }

    private fun unregisterBluetooth() {
        context.unregisterReceiver(bluetoothReceiver)
        bluetoothSettleJobs.values.forEach { it.cancel() }
        bluetoothSettleJobs.clear()
        bluetoothTracker = null
    }

    // — Firing —

    /** A foreground service doesn't keep the CPU on, so hold a wake lock while [block] runs. */
    private fun launchAwake(maxMs: Long, block: suspend CoroutineScope.() -> Unit): Job {
        val wakeLock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Automaton:automation")
            .apply { setReferenceCounted(false); acquire(maxMs) }
        return scope.launch(block = block).apply { invokeOnCompletion { wakeLock.release() } }
    }

    /** Fire all enabled automations that have exactly this [trigger] (used for network, Wi-Fi, charger, screen and headphones). */
    private fun fireAll(trigger: Trigger, data: JSONObject) {
        automations
            .filter { it.enabled && trigger in it.triggers }
            .forEach { fireAutomation(it, trigger.displayName, data) }
    }

    /** The condition that keeps a triggered automation from running, or null. */
    private suspend fun unmetCondition(automation: Automation): Condition? {
        if (automation.conditions == NO_CONDITIONS) return null
        if (automation.conditions.flatten().any { it is Condition.Wifi }) {
            // The service may have just been created and not know the network yet
            loading.join()
            while (wifiSettleJob?.isActive == true) wifiSettleJob?.join()
        }
        return automation.conditions.unmet(
            Situation.at(System.currentTimeMillis(), isPluggedIn(), batteryLevel(), latestWifi, isScreenOn())
        )
    }

    private fun setSkip(automationId: String, skip: Skip?) {
        if (skip == null && automationId !in skips && isLoaded) return
        skips = if (skip == null) skips - automationId else skips + (automationId to skip)
        scope.launch { skipStore.set(automationId, skip) }
    }

    private fun isScreenOn() = context.getSystemService(PowerManager::class.java).isInteractive

    /**
     * Run a single automation because of [event], with the given payload, and record the run. [scheduledAt] is
     * the time a daily or repeat trigger was set for. It waits for the automation's earlier runs to end.
     */
    private fun fireAutomation(automation: Automation, event: String, data: JSONObject, scheduledAt: Long? = null) {
        val triggeredAt = System.currentTimeMillis()
        // Long enough to wait for a full queue. It is released as soon as this run is over
        launchAwake(SCRIPT_TIMEOUT_MS * (MAX_WAITING_RUNS + 1) + LOAD_WAKE_MS) {
            val unmet = if (event in USER_EVENTS) null else unmetCondition(automation)
            if (unmet != null) {
                setSkip(automation.id, Skip(triggeredAt, event, SkipReason.NotMet(unmet)))
                if (event in SEEN_EVENTS) onToast?.invoke("${automation.name}: its conditions aren't met", true)
                return@launchAwake
            }
            // No waiting between these checks and joining the queue, so they stay true
            val isBusy = runQueue.isBusy(automation.id)
            // The screen can turn on and off faster than a run ends
            if (event in SCREEN_EVENTS && isBusy) {
                setSkip(automation.id, Skip(triggeredAt, event, SkipReason.StillRunning))
                return@launchAwake
            }
            if (isBusy && event in SEEN_EVENTS) {
                onToast?.invoke("${automation.name} will run after its current run", true)
            }
            val queued = runQueue.run(automation.id) { waited ->
                var current = automation
                if (waited) {
                    // It may have been edited, turned off or deleted since
                    loading.join()
                    current = automations.firstOrNull { it.id == automation.id } ?: return@run
                    if (!current.enabled && event !in USER_EVENTS) return@run
                }
                runAndRecord(current, event, data, triggeredAt, scheduledAt)
            }
            if (!queued) {
                setSkip(automation.id, Skip(triggeredAt, event, SkipReason.QueueFull))
                if (event in SEEN_EVENTS) {
                    onToast?.invoke("${automation.name}: too many runs are already waiting", true)
                }
            }
        }
    }

    private suspend fun runAndRecord(
        automation: Automation, event: String, data: JSONObject, triggeredAt: Long, scheduledAt: Long?
    ) {
        runningIds.add(automation.id)
        publishStates()
        // Unlike the time of day, this doesn't jump when the clock is changed
        val startedAt = SystemClock.elapsedRealtime()
        val contextJson = JSONObject()
            .put("event", event)
            .put("data", data)
            .put("appForeground", isAppForeground())
        val lines = try {
            runAutomation(automation, contextJson)
        } finally {
            runningIds.remove(automation.id)
        }
        val success = lines.none { it.isError }
        val output = lines.joinToString("\n") {
            if (it.isError) "Error: ${it.text}" else it.text
        }
        val record = RunRecord(
            automationId   = automation.id,
            automationName = automation.name,
            triggeredAt    = triggeredAt,
            success        = success,
            output         = output,
            durationMs     = SystemClock.elapsedRealtime() - startedAt,
            event          = event,
            scheduledAt    = scheduledAt
        )
        runLogs.add(0, record)
        if (runLogs.size > RunLogStore.CAPACITY) runLogs.removeAt(runLogs.lastIndex)
        publishStates()
        scope.launch { runLogStore.append(record) }
        onAutomationRan?.invoke(automation.name)
        // In the app, the screen already shows the result
        if (event in SEEN_EVENTS && !isAppForeground()) {
            lines.firstOrNull { it.isError }?.let { onToast?.invoke(failureMessage(automation.name, it.text), true) }
        }
    }

    private suspend fun runAutomation(automation: Automation, contextJson: JSONObject): List<JsBridge.OutputLine> {
        val values = withContext(Dispatchers.IO) { automation.effectiveSettings(secretBox::decrypt) }
        val missing = automation.settings.filter { it.key !in values }
        if (missing.isNotEmpty()) return errorLines("Fill in these settings first: ${missing.joinToString { it.label }}")
        return runScript(
            automation.script,
            contextJson.put("settings", JSONObject(values)),
            automation.id,
            automation.permissions?.resolve(values),
            automation.actions
        )
    }

    // — JS execution —

    /**
     * The system can kill the sandbox process at any time, so probe it before handing out an
     * isolate and reconnect if it's gone. Probing first means user code is never run twice.
     */
    private suspend fun openIsolate(): Pair<JavaScriptSandbox, JavaScriptIsolate> = sandboxMutex.withLock {
        jsSandbox?.let { sandbox ->
            val isolate = sandbox.newIsolate()
            try {
                isolate.evaluateJavaScriptAsync("0").await()
                return@withLock sandbox to isolate
            } catch (e: IsolateTerminatedException) {
                // The sandbox can also die because of another script that ran out of memory
                sandbox.close()
                jsSandbox = null
            } catch (e: Exception) {
                isolate.close()
                throw e
            }
        }
        check(JavaScriptSandbox.isSupported()) { "JavaScript sandbox not supported on this device" }
        val sandbox = JavaScriptSandbox.createConnectedInstanceAsync(context).await()
        jsSandbox = sandbox
        sandbox to sandbox.newIsolate()
    }

    private fun JavaScriptSandbox.newIsolate(): JavaScriptIsolate {
        if (!isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE)) return createIsolate()
        val parameters = IsolateStartupParameters()
        parameters.maxHeapSizeBytes = MAX_HEAP_MB * 1024L * 1024
        return createIsolate(parameters)
    }

    /**
     * Null [permissions] leave the script unrestricted; always pass an automation's own. [actions] are what
     * [userCode] was generated from, if it was.
     */
    suspend fun runScript(
        userCode: String,
        contextJson: JSONObject? = null,
        storageOwner: String = StorageStore.EDITOR,
        permissions: Permissions? = null,
        actions: List<Action>? = null
    ): List<JsBridge.OutputLine> {
        val ctx = contextJson ?: JSONObject()
            .put("event", EVENT_MANUAL)
            .put("data", JSONObject())
            .put("settings", JSONObject())
            .put("appForeground", isAppForeground())
        val contextPrefix = "var context = $ctx;\n"

        return try {
            val (sandbox, isolate) = openIsolate()
            isolate.use {
                val byUser = ctx.optString("event") in SEEN_EVENTS
                val endsAt = SystemClock.elapsedRealtime() + SCRIPT_TIMEOUT_MS
                val bridge = JsBridge(
                    context, scope, onToast?.let { show -> { msg -> show(msg, byUser) } }, onNotify,
                    StorageStore(context, storageOwner), permissions, this@TriggerManager.actions, onAlarm,
                    // The Playground has no widget
                    onWidgetText = if (storageOwner == StorageStore.EDITOR) null
                        else { text -> showOnWidget(storageOwner, text) },
                    onAsk = onAsk?.let { ask ->
                        { question, text, buttons ->
                            ask(question, text, buttons, endsAt - SystemClock.elapsedRealtime() - NO_ANSWER_MS)
                        }
                    },
                    onAskText = onAskText?.let { ask ->
                        { question, text ->
                            ask(question, text, endsAt - SystemClock.elapsedRealtime() - NO_ANSWER_MS)
                        }
                    }
                )

                try {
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

                    var failure: Throwable? = null
                    val evalJob = scope.launch {
                        try {
                            evalFuture.await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failure = e
                            bridge.forceComplete()
                        }
                    }

                    // Calls the script didn't await still finish, as part of the run and within its time
                    val timedOut = withTimeoutOrNull(SCRIPT_TIMEOUT_MS) {
                        bridge.awaitDone()
                        if (failure == null) bridge.awaitCalls()
                    } == null
                    evalJob.cancel()
                    bridge.cancelCalls()
                    port.close()

                    // Withdraws a question that is still open
                    bridge.forceComplete()

                    if (timedOut) return@use errorLines("Script timed out after 5 minutes")

                    failure?.let { bridge.appendError(failureText(it, userCode, actions)) }
                    val lines = bridge.getLines()
                    lines.ifEmpty { listOf(JsBridge.OutputLine("(no output)", false)) }
                } finally {
                    bridge.cancelCalls()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorLines(e.message ?: "Unknown error")
        }
    }

    // — Persistence —

    private fun persist() {
        scope.launch {
            // Saving before the saved routines are read would write over them
            loading.join()
            store.save(automations.toList())
        }
    }

    private fun errorLines(msg: String) = listOf(JsBridge.OutputLine(msg, true))

    companion object {
        private val EVENT_MANUAL = Trigger.Manual.displayName

        /** Runs the user just started by choosing the automation, so its conditions don't matter. */
        private val USER_EVENTS = setOf(EVENT_MANUAL, Trigger.Share.displayName)

        private val SCREEN_EVENTS = ScreenState.entries.map { Trigger.Screen(it).displayName }.toSet()

        /** Runs that follow something the user just did with the phone, so they should see the result. */
        private val SEEN_EVENTS = USER_EVENTS + Trigger.Nfc("", "").displayName
        private const val NETWORK_SETTLE_MS = 2_000L
        private const val CHARGER_SETTLE_MS = 2_000L
        private const val HEADPHONES_SETTLE_MS = 2_000L  // also for other Bluetooth devices
        private const val EXTRA_TRANSPORT = "android.bluetooth.device.extra.TRANSPORT"

        @SuppressLint("InlinedApi") // Older versions never report a BLE headset
        private val HEADPHONE_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID
        )
        private const val SCRIPT_TIMEOUT_MS = 5 * 60_000L
        private const val SYNTAX_TIMEOUT_MS = 5_000L
        /** Far more than a script needs, such as for the largest response fetch() accepts. */
        private const val MAX_HEAP_MB = 128
        private const val NO_ANSWER_MS = 20_000L  // left for a script to carry on without an answer
        private const val MAX_WAITING_RUNS = 20
        private const val LOAD_WAKE_MS = 30_000L  // wake lock allowance for loading, sandbox startup etc.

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
    async function speak(text)       { return __call('speak', { text: String(text) }); }
    async function ask(question, buttons = ['Yes', 'No'], text = '') {
        const r = await __call('ask', { question: String(question), buttons: [].concat(buttons).map(String), text: String(text) });
        return r.answer ?? null;
    }
    async function askText(question, text = '') {
        const r = await __call('askText', { question: String(question), text: String(text) });
        return r.answer ?? null;
    }

    async function getNowPlaying() {
        const r = await __call('getNowPlaying', {});
        return r.nowPlaying ?? null;
    }

    function __send(method, args) { __port.postMessage(JSON.stringify({ id: -1, method, args })); }
    function toast(msg)           { __send('toast', { msg: String(msg) }); }
    function vibrate(ms)          { __send('vibrate', { ms: ms || 300 }); }
    function notify(title, body)  { __send('notify', { title: String(title), body: String(body) }); }
    function alarm(title = 'Alarm', body = '') { __send('alarm', { title: String(title), body: String(body) }); }
    function mediaControl(action) { __send('mediaControl', { action: String(action) }); }
    function setVolume(percent, stream = 'media') { __send('setVolume', { percent: Number(percent), stream: String(stream) }); }
    function setSoundMode(mode)   { __send('setSoundMode', { mode: String(mode) }); }
    function setDoNotDisturb(on = true) { __send('setDoNotDisturb', { on: Boolean(on) }); }
    function torch(on = true)     { __send('torch', { on: Boolean(on) }); }
    function copyText(text)       { __send('copyText', { text: String(text) }); }
    function openUrl(url)         { __send('openUrl', { url: String(url) }); }
    function openApp(app)         { __send('openApp', { app: String(app) }); }
    function showOnWidget(text = '') { __send('showOnWidget', { text: String(text) }); }
    const storage = {
        get: async (key) => { const r = await __call('storageGet', { key }); return r.value !== undefined ? r.value : null; },
        set: async (key, value) => __call('storageSet', { key, value: String(value) })
    };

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
    }
}
