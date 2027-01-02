package com.gowthamg.automaton.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.provider.Settings
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gowthamg.automaton.NfcActivity
import com.gowthamg.automaton.ShareActivity
import com.gowthamg.automaton.Shortcuts
import com.gowthamg.automaton.Tiles
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.log.PLAYGROUND
import com.gowthamg.automaton.log.safeEvent
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Condition
import com.gowthamg.automaton.model.EVENT_MANUAL
import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.hasEnd
import com.gowthamg.automaton.model.EVENT_ROUTINE
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.SEEN_EVENTS
import com.gowthamg.automaton.model.Situation
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.idleTagMessage
import com.gowthamg.automaton.model.cleaned
import com.gowthamg.automaton.model.flatten
import com.gowthamg.automaton.model.freeTileSlot
import com.gowthamg.automaton.model.scriptType
import com.gowthamg.automaton.model.sharedData
import com.gowthamg.automaton.model.tagId
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.model.triggerInput
import com.gowthamg.automaton.model.unmet
import com.gowthamg.automaton.phone.AndroidPhoneStates
import com.gowthamg.automaton.phone.RunHost
import com.gowthamg.automaton.phone.currentBatteryLevel
import com.gowthamg.automaton.phone.isPluggedInNow
import com.gowthamg.automaton.phone.readOccurrences
import com.gowthamg.automaton.plugin.Backup
import com.gowthamg.automaton.plugin.restoredInto
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.store.AutomationStore
import com.gowthamg.automaton.store.HeldSaver
import com.gowthamg.automaton.store.HeldStore
import com.gowthamg.automaton.store.SecretBox
import com.gowthamg.automaton.store.StorageStore
import com.gowthamg.automaton.store.startKey
import com.gowthamg.automaton.triggers.LOAD_WAKE_MS
import com.gowthamg.automaton.triggers.TriggerHost
import com.gowthamg.automaton.triggers.TriggerSources
import com.gowthamg.automaton.triggers.launchAwake
import com.gowthamg.automaton.triggers.stillHolds
import com.gowthamg.automaton.ui.common.appName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
    private val host: RunHost = RunHost.None
) {
    val automations = mutableStateListOf<Automation>()
    private val recorder = RunRecorder(context, scope, automations)
    val runLogs = recorder.runLogs

    /** The automations with a run in progress, by ID. */
    val runningIds = recorder.runningIds

    /** The latest time each automation was triggered and not run, by its ID. */
    val skips get() = recorder.skips

    // Kept here so that a run and its output survive leaving the Playground
    var playgroundOutput by mutableStateOf(emptyList<JsBridge.OutputLine>())
        private set
    var isPlaygroundRunning by mutableStateOf(false)
        private set

    private val store = AutomationStore(context)
    private val secretBox = SecretBox()
    private val runner = ScriptRunner(
        context, scope, host,
        onWidgetText = recorder::showOnWidget,
        onRunRoutine = ::runRoutine,
        decrypt = secretBox::decrypt
    )
    private val heldStore = HeldStore(context)

    /** What routines hold and are to put back, as the screens see it. */
    var held by mutableStateOf(heldStore.held)
        private set

    private val putBack = PutBack(
        store = object : HeldSaver {
            override var held: Held
                get() = this@TriggerManager.held
                set(value) {
                    heldStore.held = value
                    this@TriggerManager.held = value
                }
        },
        phone = AndroidPhoneStates(context),
        now = System::currentTimeMillis,
        bootCount = ::bootCount
    )
    private fun bootCount() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    private val triggerHost = TriggerHost(
        context, scope, automations,
        fire = { automation, trigger, data, scheduledAt ->
            fireAutomation(automation, trigger.displayName, trigger.scriptType, data, scheduledAt, trigger = trigger)
        },
        end = ::endTriggers
    )
    private val sources = TriggerSources(triggerHost, find = ::find)
    private val starts = Starts()
    private val firing = Firing(
        unmetCondition = ::unmetCondition,
        current = { id ->
            loading.join()
            automations.firstOrNull { it.id == id }
        },
        skipped = recorder::setSkip,
        tell = { host.toast(it, true) },
        run = ::runAndRecord
    )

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
            retryPutBack()
            endMissed()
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
        if (automation.putBack) release(id, automation.name)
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
            if (old.changesWhatItHolds(automation)) release(automation.id, automation.name)
        }
        syncTriggers()
        persist()
    }

    /** Whether what a routine holds no longer fits it, so that it is put back at once. */
    private fun Automation.changesWhatItHolds(new: Automation) =
        putBack && (!new.enabled || triggers != new.triggers || actions != new.actions ||
            script != new.script || !new.putBack)

    /** Puts back what the routine holds, without waiting for its triggers to end. */
    fun putBackNow(id: String) = release(id, nameOf(id))

    /** Tries again what couldn't be put back, as when the app is opened. */
    fun retryPutBack() {
        putBack.pending().forEach { release(it, nameOf(it), isRetry = true) }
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
                host.toast("Couldn't save: ${e.message}", true)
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
            backup.restoredInto(automations).forEach { (restored, storage) ->
                // First, since a trigger may run it as soon as it is added
                StorageStore(context, restored.id).replaceAll(storage)
                save(restored)
            }
        }.await()
    }

    /** Works for disabled automations too. */
    fun runNow(automation: Automation) = fireAutomation(automation, EVENT_MANUAL, Trigger.Manual.scriptType, JSONObject())

    /** For a tile, widget or shortcut. */
    fun runById(id: String) {
        launchAwake(LOAD_WAKE_MS) {
            val automation = find(id)
            onTap(automation, tap(automation, isBusy = firing.isBusy(id))) { runNow(it) }
        }
    }

    /** Unlike [runById], this also waits for an earlier run to end and then runs, since each share is different. */
    fun runShared(id: String, text: String, title: String) {
        launchAwake(LOAD_WAKE_MS) {
            val automation = find(id)
            // It may no longer take shares since the sheet offered it
            if (automation != null && Trigger.Share !in automation.triggers) return@launchAwake
            onTap(automation, tap(automation, isBusy = firing.isBusy(id), waitsItsTurn = true)) {
                fireAutomation(it, Trigger.Share.displayName, Trigger.Share.scriptType, sharedData(text, title))
            }
        }
    }

    /** Runs every automation for an NFC tag the user tapped. */
    fun runForTag(tagId: String) {
        launchAwake(LOAD_WAKE_MS) {
            loading.join()
            val matches = automations.mapNotNull { a -> a.nfcTrigger(tagId)?.let { a to it } }
            // Automaton took the tag from Android, so say why nothing happens
            if (matches.isEmpty()) host.toast(automations.idleTagMessage(tagId), true)
            matches.forEach { (automation, trigger) ->
                onTap(automation, tap(automation, isBusy = firing.isBusy(automation.id))) {
                    fireAutomation(it, trigger.displayName, trigger.scriptType, JSONObject().put("name", trigger.name))
                }
            }
        }
    }

    private fun onTap(automation: Automation?, tap: Tap, run: (Automation) -> Unit) {
        when (tap) {
            // Only a routine that is there can run
            Tap.Run -> run(automation!!)
            is Tap.Say -> host.toast(tap.message, true)
            Tap.Ignore -> {}
        }
    }

    /** Call once after the phone started. */
    fun phoneStarted() {
        launchAwake(LOAD_WAKE_MS) {
            loading.join()
            triggerHost.fireAll(Trigger.PhoneStart, JSONObject())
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
            .put("sender", "Sender").put("appName", "App").put("title", "Title").put("text", "Text").put("url", "https://example.com")
            .put("location", "Location")
        val contextJson = JSONObject()
            .put("trigger", triggerInput(Trigger.Manual.scriptType, EVENT_MANUAL, System.currentTimeMillis(), null, data))
            .put("settings", JSONObject())
            .put("appOpen", host.isAppForeground)
        launchAwake(ScriptRunner.TIMEOUT_MS + LOAD_WAKE_MS) {
            val cleaned = actions.cleaned()
            onDone(runScript(cleaned.toScript(), contextJson, actions = cleaned))
        }
    }

    /** What keeps [script] from being JavaScript, or null. It is only read, not run. Null too if that isn't possible. */
    suspend fun syntaxProblem(script: String): String? = runner.syntaxProblem(script)

    /** Joins the files of a plugin; see [com.gowthamg.automaton.plugin.Linker]. Can be called off the main thread. */
    suspend fun link(request: String): String = withContext(Dispatchers.Main) { runner.link(request) }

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

    // — Putting back —

    private fun endTriggers(matches: (Automation, Trigger) -> Boolean) {
        // Now, as the next start may be right behind this
        val stands = starts.watch()
        launchAwake(LOAD_WAKE_MS) {
            // An alarm may have just created the service
            loading.join()
            automations.filter { it.enabled && it.putBack }.forEach { automation ->
                automation.triggers.filter { matches(automation, it) }.forEach { trigger ->
                    launchAwake(PUT_BACK_WAKE_MS) {
                        // After the run that made the change, which may still be going
                        firing.end(automation.id) {
                            val key = startKey(trigger)
                            if (stands(automation.id, key) && putBack.ended(automation.id, key)) {
                                finish(automation.id, automation.name)
                            }
                        }
                    }
                }
            }
        }
    }

    /** Finds the Ends that happened while Automaton wasn't there to see them. */
    private fun endMissed() {
        val before = held
        if (before.starts.isEmpty()) return
        // One that should have been put back when it was turned off or deleted
        before.starts.keys.filter { id -> automations.none { it.id == id && it.enabled && it.putBack } }
            .forEach { release(it, nameOf(it)) }
        // A trigger saved differently by now, by an update or an edit that was cut short, would never end
        automations.filter { it.enabled && it.putBack }.forEach { automation ->
            val gone = before.starts[automation.id].orEmpty().keys - automation.triggers.map(::startKey).toSet()
            if (gone.isNotEmpty()) launchAwake(PUT_BACK_WAKE_MS) {
                firing.end(automation.id) {
                    if (gone.map { putBack.ended(automation.id, it) }.any { it }) finish(automation.id, automation.name)
                }
            }
        }
        val rebooted = before.boot != bootCount()
        // Wi-Fi and VPN take a while to come up after a restart
        val waits = rebooted && automations.any { automation ->
            val keys = before.starts[automation.id].orEmpty().keys
            automation.triggers.any { (it is Trigger.Wifi || it is Trigger.Vpn) && startKey(it) in keys }
        }
        launchAwake(PUT_BACK_WAKE_MS) {
            if (waits) delay(NETWORK_UP_MS)
            val readings = sources.readings(rebooted)
            endTriggers { automation, trigger ->
                // Only a start from before: one since then is watched as usual
                val since = before.starts[automation.id]?.get(startKey(trigger))
                since != null && held.starts[automation.id]?.get(startKey(trigger)) == since &&
                    stillHolds(trigger, since, readings) == false
            }
        }
    }

    private fun release(id: String, name: String, isRetry: Boolean = false) {
        launchAwake(PUT_BACK_WAKE_MS) {
            firing.end(id) { if (!isRetry || id in putBack.pending()) finish(id, name, isRetry) }
        }
    }

    private fun nameOf(id: String) = automations.firstOrNull { it.id == id }?.name ?: "A deleted routine"

    /** Puts back what the routine holds and records what happened. */
    private fun finish(id: String, name: String, isRetry: Boolean = false) {
        val report = putBack.release(id)
        // A retry that got nowhere was already said
        if (report.put.isEmpty() && report.leftAlone.isEmpty() && isRetry) return
        val record = report.record(id, name, System.currentTimeMillis()) ?: return
        recorder.add(record)
        Logs.get()?.add(id, "put back", "\"$name\" ${record.output.replace("\n", "; ")}")
        val tag = "putback:$id"
        if (report.failed.isEmpty()) {
            host.removeNotification(tag)
            // What failed before may work now
            putBack.pending().filter { it != id }.forEach { release(it, nameOf(it), isRetry = true) }
        } else {
            host.notify(
                "$name couldn't put things back",
                "Check that Automaton still has access, then open it.",
                tag, null
            )
        }
    }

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
        chain: List<String> = emptyList(), trigger: Trigger? = null
    ) {
        val triggeredAt = System.currentTimeMillis()
        // Also when the start is then skipped: what the trigger began is still so
        if (trigger != null) starts.fired(automation.id, startKey(trigger))
        val screen = if (isScreenOn()) "on" else "off"
        Logs.get()?.add(
            automation.id, "trigger", "\"${automation.name}\" ${safeEvent(event)}, screen $screen",
            event.takeIf { safeEvent(it) != it }
        )
        // Long enough to wait for a full queue. It is released as soon as this run is over
        launchAwake(ScriptRunner.TIMEOUT_MS * (Firing.MAX_WAITING_RUNS + 1) + LOAD_WAKE_MS) {
            firing.fire(automation, Cause(event, type, data, triggeredAt, scheduledAt, chain, trigger))
        }
    }

    private suspend fun runAndRecord(automation: Automation, cause: Cause) {
        val event = cause.event
        // A script may run another routine, so they all have to be there
        loading.join()
        // Only a run that something will end notes what it changes
        val trigger = cause.trigger?.takeIf { automation.putBack && it.hasEnd && it in automation.triggers }
        if (trigger != null) {
            val isTimed = trigger is Trigger.DailyTime || trigger is Trigger.Sun
            putBack.begin(automation.id, startKey(trigger), cause.scheduledAt.takeIf { isTimed })
            sources.watchEnds(automation)
        }
        val lines = recorder.record(automation, event, cause.triggeredAt, cause.scheduledAt) {
            val contextJson = JSONObject()
                .put("trigger", triggerInput(cause.type, event, cause.triggeredAt, cause.scheduledAt, cause.data))
                .put("appOpen", host.isAppForeground)
            runner.run(
                automation, contextJson, cause.chain + automation.id,
                trigger?.let { putBack.recorder(automation.id) }
            )
        }
        host.routineRan(automation.name)
        // In the app, the screen already shows the result
        if (event in SEEN_EVENTS && !host.isAppForeground) {
            lines.firstOrNull { it.isError }?.let { host.toast(failureMessage(automation.name, it.text), true) }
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
        const val NETWORK_UP_MS = 2 * 60_000L
        /** An end waits for the run before it, which can take the whole of a script's time. */
        const val PUT_BACK_WAKE_MS = ScriptRunner.TIMEOUT_MS + LOAD_WAKE_MS
    }
}
