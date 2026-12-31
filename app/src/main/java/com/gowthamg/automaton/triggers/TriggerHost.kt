package com.gowthamg.automaton.triggers

import android.content.Context
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.launchAwake
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.json.JSONObject

/** What a [TriggerSource] sees of its owner. */
internal class TriggerHost(
    val context: Context,
    private val scope: CoroutineScope,
    /** The owner's list, only read by sources. */
    val automations: List<Automation>,
    /** Runs one automation because of [trigger], with what it has to tell. [scheduledAt] is the time a timed trigger was set for. */
    val fire: (automation: Automation, trigger: Trigger, data: JSONObject, scheduledAt: Long?) -> Unit
) {
    fun launchAwake(maxMs: Long, block: suspend CoroutineScope.() -> Unit): Job =
        scope.launchAwake(context, maxMs, block)

    /** Fire all enabled automations that have exactly this [trigger] (used for network, Wi-Fi, charger, screen and headphones). */
    fun fireAll(trigger: Trigger, data: JSONObject) {
        automations
            .filter { it.enabled && trigger in it.triggers }
            .forEach { fire(it, trigger, data, null) }
    }
}

/** One mechanism behind triggers. Main-thread only. */
internal interface TriggerSource {
    /** Registers or unregisters what the enabled automations need now. */
    fun sync()

    fun close()
}
