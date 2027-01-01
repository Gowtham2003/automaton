package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Condition
import com.gowthamg.automaton.model.SCREEN_EVENTS
import com.gowthamg.automaton.model.SEEN_EVENTS
import com.gowthamg.automaton.model.Skip
import com.gowthamg.automaton.model.SkipReason
import com.gowthamg.automaton.model.USER_EVENTS
import org.json.JSONObject

/** Why a routine is to run. */
internal data class Cause(
    /** What started it: a trigger's `displayName`, or one of the other events. */
    val event: String,
    /** The trigger's `type` in scripts. */
    val type: String,
    val data: JSONObject,
    val triggeredAt: Long,
    /** The time a daily or repeat trigger was set for. */
    val scheduledAt: Long? = null,
    /** The IDs of the routines that led to this run. */
    val chain: List<String> = emptyList()
)

/**
 * Whether a routine that was triggered runs, and when: its conditions, its earlier runs, and what is said and
 * kept if it doesn't. Main-thread only.
 */
internal class Firing(
    /** The condition that keeps the routine from running now, or null. */
    private val unmetCondition: suspend (Automation) -> Condition?,
    /** The routine with this ID as it is now, or null if it was deleted. */
    private val current: suspend (id: String) -> Automation?,
    private val skipped: (id: String, Skip) -> Unit,
    /** Says something to the user who just started the routine. */
    private val tell: (String) -> Unit,
    /** Runs it and records the run. */
    private val run: suspend (Automation, Cause) -> Unit
) {
    /** One routine's runs take turns, since two at once would lose each other's changes to storage. */
    private val queue = RunQueue(MAX_WAITING_RUNS)

    /** Whether a run of the routine is in progress or waiting. */
    fun isBusy(id: String) = queue.isBusy(id)

    /** Returns once the run is over, or it is clear that there won't be one. */
    suspend fun fire(automation: Automation, cause: Cause) {
        val event = cause.event
        fun skip(reason: SkipReason) = skipped(automation.id, Skip(cause.triggeredAt, event, reason))

        val unmet = if (event in USER_EVENTS) null else unmetCondition(automation)
        if (unmet != null) {
            skip(SkipReason.NotMet(unmet))
            if (event in SEEN_EVENTS) tell("${automation.name}: its conditions aren't met")
            return
        }
        // No waiting between these checks and joining the queue, so they stay true
        val isBusy = queue.isBusy(automation.id)
        // The screen can turn on and off faster than a run ends
        if (event in SCREEN_EVENTS && isBusy) return skip(SkipReason.StillRunning)
        if (isBusy && event in SEEN_EVENTS) tell("${automation.name} will run after its current run")
        val queued = queue.run(automation.id) { waited ->
            var latest = automation
            if (waited) {
                // It may have been edited, turned off or deleted since
                latest = current(automation.id) ?: return@run
                if (!latest.enabled && event !in USER_EVENTS) return@run
            }
            run(latest, cause)
        }
        if (!queued) {
            skip(SkipReason.QueueFull)
            if (event in SEEN_EVENTS) tell("${automation.name}: too many runs are already waiting")
        }
    }

    companion object {
        const val MAX_WAITING_RUNS = 20
    }
}
