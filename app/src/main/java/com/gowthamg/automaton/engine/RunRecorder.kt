package com.gowthamg.automaton.engine

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.log.runText
import com.gowthamg.automaton.log.skipText
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.Skip
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.store.RunLogStore
import com.gowthamg.automaton.store.SkipStore
import com.gowthamg.automaton.store.WidgetTextStore
import com.gowthamg.automaton.store.cleanWidgetText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What has happened to automations: runs, runs in progress, skips and the text their scripts put on widgets.
 * Keeps them saved, and publishes the [RunStates] tiles and widgets show. Main-thread only.
 */
internal class RunRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
    /** The owner's list, only read here. */
    private val automations: List<Automation>
) {
    val runLogs = mutableStateListOf<RunRecord>()

    /** The automations with a run in progress, by ID. */
    val runningIds = mutableStateListOf<String>()

    private val runLogStore = RunLogStore(context)
    private val widgetTextStore = WidgetTextStore(context)
    private val skipStore = SkipStore(context)

    /** The latest time each automation was triggered and not run, by its ID. */
    var skips by mutableStateOf(emptyMap<String, Skip>())
        private set

    /** By automation ID; empty if a script removed its text. */
    private var widgetTexts = emptyMap<String, String>()
    private var isLoaded = false

    /** Call once, after the automations are loaded. Nothing is published before this. */
    suspend fun load() {
        // An automation may already have run and logged while this was loading
        val known = runLogs.map { it.id }.toSet()
        runLogs.addAll(runLogStore.load().filter { it.id !in known })
        widgetTexts = widgetTextStore.load() + widgetTexts
        skips = skipStore.load() + skips
        isLoaded = true
        publish()
    }

    /** Shows the current state in tiles and widgets. */
    fun publish() {
        if (isLoaded) RunStates.current.value = runStates(automations, runningIds, runLogs, widgetTexts)
    }

    /** Calls [run] as a run of [automation], and records what it printed. */
    suspend fun record(
        automation: Automation, event: String, triggeredAt: Long, scheduledAt: Long?,
        run: suspend () -> List<JsBridge.OutputLine>
    ): List<JsBridge.OutputLine> {
        runningIds.add(automation.id)
        publish()
        // Unlike the time of day, this doesn't jump when the clock is changed
        val startedAt = SystemClock.elapsedRealtime()
        val lines = try {
            run()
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
        add(record)
        logRun(automation.id, automation.name, event, record.durationMs ?: 0, lines)
        return lines
    }

    /** Keeps a record of something a routine did. */
    fun add(record: RunRecord) {
        runLogs.add(0, record)
        if (runLogs.size > RunLogStore.CAPACITY) runLogs.removeAt(runLogs.lastIndex)
        publish()
        scope.launch { runLogStore.append(record) }
    }

    fun setSkip(automationId: String, skip: Skip?) {
        if (skip == null && automationId !in skips && isLoaded) return
        if (skip != null) Logs.get()?.add(automationId, "skip", skipText(skip.reason))
        skips = if (skip == null) skips - automationId else skips + (automationId to skip)
        scope.launch { skipStore.set(automationId, skip) }
    }

    fun showOnWidget(automationId: String, text: String) {
        // It may have been deleted during the run
        if (isLoaded && automations.none { it.id == automationId }) return
        val clean = cleanWidgetText(text)
        widgetTexts = widgetTexts + (automationId to clean)
        publish()
        scope.launch { widgetTextStore.set(automationId, clean) }
    }

    /** Drops what is kept for a deleted automation. Its runs stay in the log. */
    fun forget(automationId: String) {
        widgetTexts = widgetTexts - automationId
        setSkip(automationId, null)
        scope.launch { widgetTextStore.set(automationId, "") }
    }

    fun close() {
        RunStates.current.value = null
    }
}

/** Adds a run to the debug log. What it printed is only shared if the user asks for details. */
internal fun logRun(
    routine: String, name: String?, event: String, durationMs: Long, lines: List<JsBridge.OutputLine>
) {
    val log = Logs.get() ?: return
    // Whatever goes wrong here, the run is over and recorded
    runCatching {
        // Line by line, since a long output is cut in the middle of one
        val errors = lines.filter { it.isError }.map { log.mask(it.text) }
        val text = runText(event, errors.isEmpty(), durationMs, errors)
        val output = lines.joinToString("\n") { log.mask(it.text) }
        log.add(routine, "run", if (name == null) text else "\"$name\" $text", output.ifEmpty { null })
    }
}
