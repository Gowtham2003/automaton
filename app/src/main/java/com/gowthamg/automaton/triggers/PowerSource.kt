package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.batteryStatus
import com.gowthamg.automaton.batteryLevel
import com.gowthamg.automaton.isPluggedIn
import com.gowthamg.automaton.plugType
import com.gowthamg.automaton.currentBatteryLevel
import com.gowthamg.automaton.currentPower
import com.gowthamg.automaton.isPluggedInNow
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.ChangeDetector
import com.gowthamg.automaton.EdgeDetector
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.PlugType
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.chargerTriggers
import com.gowthamg.automaton.isMet
import com.gowthamg.automaton.launchAwake
import com.gowthamg.automaton.runsFor
import com.gowthamg.automaton.sourceKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Battery level and charger triggers, which share one broadcast. */
internal class PowerSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    private val batteryEdges = EdgeDetector()
    private var batteryReceiverRegistered = false

    // Charger: null while no enabled automation needs it
    private var chargerChanges: ChangeDetector<PlugType?>? = null
    private var latestPlug: PlugType? = null
    private var chargerSettleJob: Job? = null

    override fun sync() {
        syncCharger()
        syncBatteryReceiver()
    }

    override fun close() {
        if (batteryReceiverRegistered) unregisterBatteryReceiver()
        chargerSettleJob?.cancel()
    }

    private fun syncCharger() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Charger } }
        if (needed && chargerChanges == null) {
            // Registering the receiver reports the current state straight away; that isn't a change
            latestPlug = context.batteryStatus()?.plugType()
            chargerChanges = ChangeDetector(latestPlug)
        } else if (!needed) {
            chargerSettleJob?.cancel()
            chargerChanges = null
        }
    }

    /** The charger trigger uses the same broadcast. */
    private fun syncBatteryReceiver() {
        val needed = chargerChanges != null ||
            host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.BatteryLevel } }
        if (needed && !batteryReceiverRegistered) registerBatteryReceiver()
        else if (!needed && batteryReceiverRegistered) unregisterBatteryReceiver()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            intent.batteryLevel()?.let { checkBatteryTriggers(it) }
            if (chargerChanges != null) onPlug(intent.plugType())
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
    fun prime(automation: Automation) {
        automation.triggers.filterIsInstance<Trigger.BatteryLevel>().forEach {
            batteryEdges.prime(batteryKey(automation, it), it.isMet(context.currentBatteryLevel()))
        }
    }

    fun unprime(automation: Automation) {
        automation.triggers.filterIsInstance<Trigger.BatteryLevel>().forEach {
            batteryEdges.remove(batteryKey(automation, it))
        }
    }

    private fun batteryKey(automation: Automation, trigger: Trigger.BatteryLevel) =
        "${automation.id}/${trigger.condition}/${trigger.threshold}"

    private fun checkBatteryTriggers(level: Int) {
        host.automations.filter { it.enabled }.forEach { automation ->
            automation.triggers.filterIsInstance<Trigger.BatteryLevel>().forEach { trigger ->
                if (batteryEdges.update(batteryKey(automation, trigger), trigger.isMet(level))) {
                    val data = JSONObject()
                        .put("level", level)
                        .put("threshold", trigger.threshold)
                        .put("direction", trigger.condition.label)
                    host.fire(automation, trigger, data, null)
                }
            }
        }
    }

    /** Waits for the connection to settle, since a loose plug or fast charging can drop it briefly. */
    private fun onPlug(plug: PlugType?) {
        if (plug == latestPlug) return
        latestPlug = plug
        chargerSettleJob?.cancel()
        chargerSettleJob = host.launchAwake(CHARGER_SETTLE_MS + LOAD_WAKE_MS) {
            delay(CHARGER_SETTLE_MS)
            val changes = chargerChanges ?: return@launchAwake
            val old = changes.last
            if (!changes.update(plug)) return@launchAwake
            val fired = chargerTriggers(old, plug)
            host.automations.filter { it.enabled }.forEach { automation ->
                automation.triggers.runsFor(fired).forEach { trigger ->
                    val data = JSONObject()
                        .put("connected", trigger.connected)
                        .put("level", context.currentBatteryLevel())
                        .putOpt("source", sourceKey(trigger, old, plug))
                    host.fire(automation, trigger, data, null)
                }
            }
        }
    }

    private companion object {
        const val CHARGER_SETTLE_MS = 2_000L
    }
}
