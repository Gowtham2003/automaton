package com.gowthamg.automaton.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.isMet
import com.gowthamg.automaton.phone.batteryLevel
import com.gowthamg.automaton.phone.batteryStatus
import com.gowthamg.automaton.phone.currentBatteryLevel
import com.gowthamg.automaton.phone.plugType
import org.json.JSONObject

/** Battery level and charger triggers, which share one broadcast. */
internal class PowerSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    private val batteryEdges = EdgeDetector()
    private var batteryReceiverRegistered = false

    // Charger: null while no enabled automation needs it
    private var charger: SettledValue<PlugType?>? = null

    override fun sync() {
        syncCharger()
        syncBatteryReceiver()
    }

    override fun close() {
        if (batteryReceiverRegistered) unregisterBatteryReceiver()
        charger?.cancel()
    }

    private fun syncCharger() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Charger } }
        if (needed && charger == null) {
            // Registering the receiver reports the current state straight away; that isn't a change
            charger = SettledValue(context.batteryStatus()?.plugType(), host.settling())
        } else if (!needed) {
            charger?.cancel()
            charger = null
        }
    }

    /** The charger trigger uses the same broadcast. */
    private fun syncBatteryReceiver() {
        val needed = charger != null ||
            host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.BatteryLevel } }
        if (needed && !batteryReceiverRegistered) registerBatteryReceiver()
        else if (!needed && batteryReceiverRegistered) unregisterBatteryReceiver()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            intent.batteryLevel()?.let { checkBatteryTriggers(it) }
            onPlug(intent.plugType())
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
                val isMet = trigger.isMet(level)
                if (!isMet && automation.putBack) host.end { a, t -> a.id == automation.id && t == trigger }
                if (batteryEdges.update(batteryKey(automation, trigger), isMet)) {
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
        charger?.report(plug) { old, new ->
            val fired = chargerTriggers(old, new)
            fired.forEach(host::endAll)
            host.automations.runsFor { it in fired }.forEach { (automation, trigger) ->
                val changed = trigger as Trigger.Charger
                val data = JSONObject()
                    .put("connected", changed.connected)
                    .put("level", context.currentBatteryLevel())
                    .putOpt("source", sourceKey(changed, old, new))
                host.fire(automation, changed, data, null)
            }
        }
    }
}
