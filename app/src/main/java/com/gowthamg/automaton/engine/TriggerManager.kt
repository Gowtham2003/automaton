package com.gowthamg.automaton.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gowthamg.automaton.NfcActivity
import com.gowthamg.automaton.ShareActivity
import com.gowthamg.automaton.Shortcuts
import com.gowthamg.automaton.Tiles
import com.gowthamg.automaton.freeTileSlot
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.log.PLAYGROUND
import com.gowthamg.automaton.log.safeEvent
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Condition
import com.gowthamg.automaton.model.EVENT_MANUAL
import com.gowthamg.automaton.model.EVENT_ROUTINE
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.SCREEN_EVENTS
import com.gowthamg.automaton.model.SEEN_EVENTS
import com.gowthamg.automaton.model.Situation
import com.gowthamg.automaton.model.Skip
import com.gowthamg.automaton.model.SkipReason
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.USER_EVENTS
import com.gowthamg.automaton.model.cleaned
import com.gowthamg.automaton.model.flatten
import com.gowthamg.automaton.model.scriptType
import com.gowthamg.automaton.model.sharedData
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.model.triggerInput
import com.gowthamg.automaton.model.unmet
import com.gowthamg.automaton.phone.currentBatteryLevel
import com.gowthamg.automaton.phone.isPluggedInNow
import com.gowthamg.automaton.phone.readOccurrences
import com.gowthamg.automaton.plugin.Backup
import com.gowthamg.automaton.plugin.replacedBy
import com.gowthamg.automaton.plugin.restoredOver
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.store.AutomationStore
import com.gowthamg.automaton.store.SecretBox
import com.gowthamg.automaton.store.StorageStore
import com.gowthamg.automaton.tagId
import com.gowthamg.automaton.triggers.LOAD_WAKE_MS
import com.gowthamg.automaton.triggers.TriggerHost
import com.gowthamg.automaton.triggers.TriggerSources
import com.gowthamg.automaton.triggers.launchAwake
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.GeneralSecurityException

/**
 * Holds the automations and decides what runs. [TriggerSources] listen for triggers, [ScriptRunner] runs
 * scripts and [RunRecorder] keeps what happened.
 *
 * Not thread-safe: call from the main thread, and pass a main-thread [scope].
 */
class TriggerManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val isAppForeground: () -> Boolean = { true },
    /** `byUser` if it's about something the user just did, so they should see it even outside the app. */
    private val onToast: ((msg: String, byUser: Boolean) -> Unit)? = null,
    private val onNotify: ((title: String, body: String, tag: String?, url: String?) -> Unit)? = null,
    private val onRemoveNotification: ((tag: String) -> Unit)? = null,
    private val onAutomationRan: ((name: String) -> Unit)? = null,
    private val onAlarm: ((title: String, body: String) -> Unit)? = null,
    private val onAsk: (suspend (question: String, text: String, buttons: List<String>, maxMs: Long) -> String?)? = null,
    private val onAskText: (suspend (question: String, text: String, maxMs: Long) -> String?)? = null
) {
    val automations = mutableStateListOf<Automation>()
    private val recorder = RunRecorder(context, scope, automations)
    val runLogs = recorder.runLogs

    /** The automations with a run in progress, by ID. */
    val runningIds = recorder.runningIds

    /** The latest time each automation was triggered and not run, by its ID. */
    val skips get() = recorder.skips

    /** One routine's runs take turns, since two at once would lose each other's changes to storage. */
    private val runQueue = RunQueue(MAX_WAITING_RUNS)

    // Kept here so that a run and its output survive leaving the Playground
    var playgroundOutput by mutableStateOf(emptyList<JsBridge.OutputLine>())
        private set
    var isPlaygroundRunning by mutableStateOf(false)
        private set

    private val store = AutomationStore(context)
    private val secretBox = SecretBox()
    private val runner = ScriptRunner(
        context, scope, isAppForeground, onToast, onNotify, onRemoveNotification,
        onAlarm, onAsk, onAskText,
        onWidgetText = recorder::showOnWidget,
        onRunRoutine = ::runRoutine,
        decrypt = secretBox::decrypt
    )
    private val host = TriggerHost(context, scope, automations) { automation, trigger, data, scheduledAt ->
        fireAutomation(automation, trigger.displayName, trigger.scriptType, data, scheduledAt)
    }
    private val sources = TriggerSources(host, find = ::find)

    /** Whether the saved routines have been read. Until then, an empty list doesn't mean there are none. */
    var isLoaded by mutableStateOf(false)
        private set

    private val loading: Job

    init {
        loading = scope.launch {
            val saved = store.load()
            // Unreadable automations get their copy too. If some are unknown, the shared data has to stay
            store.savedIds()?.let { StorageStore.migrateShared(context, it + StorageStore.EDITOR) }
            automations.addAll(saved)
            isLoaded = true
            automations.forEach { sources.prime(it) }
            if (saved.isNotEmpty()) syncTriggers() else sources.syncNotifications()
            recorder.load()
        }
    }

    // — Public API —

    fun add(automation: Automation) {
        automations.add(automation)
        sources.prime(automation)
        syncTriggers()
        persist()
    }

    fun remove(id: String) {
        val automation = automations.firstOrNull { it.id == id } ?: return
        sources.cancelAlarm(automation)
        sources.unprime(automation)
        automations.remove(automation)
        syncTriggers()
        persist()
        recorder.forget(id)
        scope.launch { StorageStore(context, id).clear() }
    }

    fun update(automation: Automation) {
        val index = automations.indexOfFirst { it.id == automation.id }
        if (index >= 0) {
            val old = automations[index]
            // Its reason may no longer apply
            if (old.triggers != automation.triggers || old.conditions != automation.conditions) {
                recorder.setSkip(automation.id, null)
            }
            sources.unprime(old)
            automations[index] = automation
            sources.prime(automation)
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
    fun runNow(automation: Automation) = fireAutomation(automation, EVENT_MANUAL, Trigger.Manual.scriptType, JSONObject())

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
            fireAutomation(automation, Trigger.Share.displayName, Trigger.Share.scriptType, sharedData(text, title))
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
                fireAutomation(
                    automation, trigger.displayName, trigger.scriptType, JSONObject().put("name", trigger.name)
                )
            }
        }
    }

    /** Call once after the phone started. */
    fun phoneStarted() {
        launchAwake(LOAD_WAKE_MS) {
            loading.join()
            host.fireAll(Trigger.PhoneStart, JSONObject())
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
        launchAwake(ScriptRunner.TIMEOUT_MS + LOAD_WAKE_MS) {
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
            .put("appName", "App").put("title", "Title").put("text", "Text").put("url", "https://example.com")
            .put("location", "Location")
        val contextJson = JSONObject()
            .put("trigger", triggerInput(Trigger.Manual.scriptType, EVENT_MANUAL, System.currentTimeMillis(), null, data))
            .put("settings", JSONObject())
            .put("appOpen", isAppForeground())
        launchAwake(ScriptRunner.TIMEOUT_MS + LOAD_WAKE_MS) {
            val cleaned = actions.cleaned()
            onDone(runScript(cleaned.toScript(), contextJson, actions = cleaned))
        }
    }

    /** What keeps [script] from being JavaScript, or null. It is only read, not run. Null too if that isn't possible. */
    suspend fun syntaxProblem(script: String): String? = runner.syntaxProblem(script)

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
        val startedAt = SystemClock.elapsedRealtime()
        val lines = runner.run(userCode, contextJson, storageOwner, permissions, actions)
        if (storageOwner == StorageStore.EDITOR) {
            logRun(PLAYGROUND, null, EVENT_MANUAL, SystemClock.elapsedRealtime() - startedAt, lines)
        }
        return lines
    }

    fun close() {
        recorder.close()
        sources.close()
        runner.close()
    }

    // — Trigger sync —

    private fun syncTriggers() {
        sources.sync()
        Tiles.enableOnly(context, automations.mapNotNull { it.tileSlot }.toSet())
        ShareActivity.offer(context, automations.any { it.takesShares })
        NfcActivity.offer(context, automations.any { a ->
            a.enabled && a.triggers.any { it is Trigger.Nfc && it.tagId.isNotEmpty() }
        })
        Shortcuts.sync(context, automations)
        recorder.publish()
    }

    /** Call when Wi-Fi names may have become readable. */
    fun restartWifi() = sources.restartWifi()

    /** Also called when the clock, time zone or exact-alarm permission may have changed. */
    fun syncAlarms() = sources.syncAlarms()

    fun fireAlarmById(id: String) = sources.fireAlarm(id)

    /** For the calendar's alarm, which may have just created the service. */
    fun fireCalendar() {
        launchAwake(LOAD_WAKE_MS) {
            loading.join()
            sources.syncCalendar()
        }
    }

    // — Firing —

    /** For a script: starts another routine and doesn't wait for it. [chain] is as in [routineToRun]. */
    private fun runRoutine(wanted: String, chain: List<String>) =
        fireAutomation(routineToRun(automations, wanted, chain), EVENT_ROUTINE, EVENT_ROUTINE, JSONObject(), chain = chain)

    private fun launchAwake(maxMs: Long, block: suspend CoroutineScope.() -> Unit) =
        scope.launchAwake(context, maxMs, block)

    /** The condition that keeps a triggered automation from running, or null. */
    private suspend fun unmetCondition(automation: Automation): Condition? {
        if (automation.conditions == NO_CONDITIONS) return null
        if (automation.conditions.flatten().any { it is Condition.Wifi }) {
            // The service may have just been created and not know the network yet
            loading.join()
            sources.awaitWifi()
        }
        val now = System.currentTimeMillis()
        val needsEvents = automation.conditions.flatten().any { it is Condition.CalendarEvent }
        // A day each side, as all-day events are stored by their date in UTC
        val events = if (!needsEvents) null else withContext(Dispatchers.IO) {
            context.readOccurrences(now - DAY_MS, now + DAY_MS)
        }
        return automation.conditions.unmet(
            Situation.at(
                now, context.isPluggedInNow(), context.currentBatteryLevel(),
                sources.latestWifi, isScreenOn(), isOnline(), events = events
            )
        )
    }

    /** A network stuck at a login page isn't validated. */
    private fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private fun isScreenOn() = context.getSystemService(PowerManager::class.java).isInteractive

    /**
     * Run a single automation because of [event], with the given payload, and record the run. [scheduledAt] is
     * the time a daily or repeat trigger was set for. It waits for the automation's earlier runs to end. [chain] has the
     * IDs of the routines that led to this run.
     */
    private fun fireAutomation(
        automation: Automation, event: String, type: String, data: JSONObject, scheduledAt: Long? = null,
        chain: List<String> = emptyList()
    ) {
        val triggeredAt = System.currentTimeMillis()
        val screen = if (isScreenOn()) "on" else "off"
        Logs.get()?.add(
            automation.id, "trigger", "\"${automation.name}\" ${safeEvent(event)}, screen $screen",
            event.takeIf { safeEvent(it) != it }
        )
        // Long enough to wait for a full queue. It is released as soon as this run is over
        launchAwake(ScriptRunner.TIMEOUT_MS * (MAX_WAITING_RUNS + 1) + LOAD_WAKE_MS) {
            val unmet = if (event in USER_EVENTS) null else unmetCondition(automation)
            if (unmet != null) {
                recorder.setSkip(automation.id, Skip(triggeredAt, event, SkipReason.NotMet(unmet)))
                if (event in SEEN_EVENTS) onToast?.invoke("${automation.name}: its conditions aren't met", true)
                return@launchAwake
            }
            // No waiting between these checks and joining the queue, so they stay true
            val isBusy = runQueue.isBusy(automation.id)
            // The screen can turn on and off faster than a run ends
            if (event in SCREEN_EVENTS && isBusy) {
                recorder.setSkip(automation.id, Skip(triggeredAt, event, SkipReason.StillRunning))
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
                runAndRecord(current, event, type, data, triggeredAt, scheduledAt, chain)
            }
            if (!queued) {
                recorder.setSkip(automation.id, Skip(triggeredAt, event, SkipReason.QueueFull))
                if (event in SEEN_EVENTS) {
                    onToast?.invoke("${automation.name}: too many runs are already waiting", true)
                }
            }
        }
    }

    private suspend fun runAndRecord(
        automation: Automation, event: String, type: String, data: JSONObject, triggeredAt: Long, scheduledAt: Long?,
        chain: List<String>
    ) {
        // A script may run another routine, so they all have to be there
        loading.join()
        val lines = recorder.record(automation, event, triggeredAt, scheduledAt) {
            val contextJson = JSONObject()
                .put("trigger", triggerInput(type, event, triggeredAt, scheduledAt, data))
                .put("appOpen", isAppForeground())
            runner.run(automation, contextJson, chain + automation.id)
        }
        onAutomationRan?.invoke(automation.name)
        // In the app, the screen already shows the result
        if (event in SEEN_EVENTS && !isAppForeground()) {
            lines.firstOrNull { it.isError }?.let { onToast?.invoke(failureMessage(automation.name, it.text), true) }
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

    private companion object {
        const val DAY_MS = 24 * 60 * 60_000L

        const val MAX_WAITING_RUNS = 20
    }
}
