package com.gowthamg.automaton.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.ChangeDetector
import com.gowthamg.automaton.EdgeDetector
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.isMet
import com.gowthamg.automaton.launchAwake
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONObject

/** What the last broadcast said, so that conditions agree with the triggers. */
private fun Context.batteryStatus(): Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

internal fun Context.currentBatteryLevel(): Int = batteryStatus()?.batteryLevel()
    ?: getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

internal fun Context.isPluggedInNow(): Boolean = batteryStatus()?.isPluggedIn() == true

/** In percent, or null if the broadcast doesn't say. */
private fun Intent.batteryLevel(): Int? {
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level >= 0 && scale > 0) level * 100 / scale else null
}

/** Any power source counts, even if the battery is full and not charging. */
private fun Intent.isPluggedIn() = getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0

/** Battery level and charger triggers, which share one broadcast. */
internal class PowerSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    private val batteryEdges = EdgeDetector()
    private var batteryReceiverRegistered = false

    // Charger: null while no enabled automation needs it
    private var chargerChanges: ChangeDetector<Boolean>? = null
    private var latestPluggedIn = false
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
            latestPluggedIn = context.isPluggedInNow()
            chargerChanges = ChangeDetector(latestPluggedIn)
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
                        .put("condition", trigger.condition.label)
                    host.fire(automation, trigger.displayName, data, null)
                }
            }
        }
    }

    /** Waits for the connection to settle, since a loose plug or fast charging can drop it briefly. */
    private fun onPluggedIn(pluggedIn: Boolean) {
        if (pluggedIn == latestPluggedIn) return
        latestPluggedIn = pluggedIn
        chargerSettleJob?.cancel()
        chargerSettleJob = host.launchAwake(CHARGER_SETTLE_MS + LOAD_WAKE_MS) {
            delay(CHARGER_SETTLE_MS)
            if (chargerChanges?.update(pluggedIn) == true) {
                host.fireAll(
                    Trigger.Charger(pluggedIn),
                    JSONObject().put("connected", pluggedIn).put("level", context.currentBatteryLevel())
                )
            }
        }
    }

    private companion object {
        const val CHARGER_SETTLE_MS = 2_000L
    }
}
