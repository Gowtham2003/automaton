package com.gowthamg.automaton.engine

import android.content.Context
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.lastRun
import com.gowthamg.automaton.model.missingSettings
import com.gowthamg.automaton.store.AutomationStore
import com.gowthamg.automaton.store.RunLogStore
import com.gowthamg.automaton.store.WidgetTextStore
import kotlinx.coroutines.flow.MutableStateFlow

/** What Quick Settings tiles and widgets show about an automation. */
data class RunState(
    val automationId: String,
    val name: String,
    val tileSlot: Int?,
    val isEnabled: Boolean,
    val needsSetup: Boolean,
    val isRunning: Boolean,
    /** Null if it hasn't run yet. */
    val lastRanAt: Long?,
    val lastRunFailed: Boolean,
    /** What the script chose to show on widgets, or null. */
    val customText: String? = null
) {
    /** Whether a tap can run it. */
    val canRun get() = isEnabled && !needsSetup

    /** What to show instead of the last result, or null. */
    val status: String?
        get() = when {
            isRunning -> "Running…"
            needsSetup -> "Needs setup"
            !isEnabled -> "Off"
            else -> null
        }

    /** [customText], unless something matters more. After a failed run it is probably out of date. */
    val liveText: String? get() = customText.takeIf { status == null && !lastRunFailed }
}

/** [runs] must be newest first. */
fun runStates(
    automations: List<Automation>,
    runningIds: Collection<String> = emptyList(),
    runs: List<RunRecord> = emptyList(),
    widgetTexts: Map<String, String> = emptyMap()
): List<RunState> = automations.map { automation ->
    val lastRun = runs.lastRun(automation.id)
    RunState(
        automationId = automation.id,
        name = automation.name,
        tileSlot = automation.tileSlot,
        isEnabled = automation.enabled,
        needsSetup = automation.missingSettings().isNotEmpty(),
        isRunning = automation.id in runningIds,
        lastRanAt = lastRun?.triggeredAt,
        lastRunFailed = lastRun?.success == false,
        customText = widgetTexts[automation.id]?.ifEmpty { null }
    )
}

object RunStates {
    /** Set by [TriggerManager] through [RunRecorder]. Null while it isn't running or is still loading; then use [load]. */
    val current = MutableStateFlow<List<RunState>?>(null)

    suspend fun load(context: Context): List<RunState> = runStates(
        AutomationStore(context).load(),
        runs = RunLogStore(context).load(),
        widgetTexts = WidgetTextStore(context).load()
    )
}

/** Names the routine, since a widget can have several of these buttons. */
internal fun runButtonDescription(name: String, canRun: Boolean, failed: Boolean): String = when {
    !canRun -> "Open Automaton for $name"
    failed -> "Run $name, last run failed"
    else -> "Run $name"
}
