package com.gowthamg.automaton.triggers

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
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

/** What the last broadcast said, so that conditions agree with the triggers. */
private fun Context.batteryStatus(): Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

internal fun Context.currentBatteryLevel(): Int = batteryStatus()?.batteryLevel()
    ?: getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

internal fun Context.isPluggedInNow(): Boolean = batteryStatus()?.isPluggedIn() == true

/** The battery level in percent, and what powers the phone, which is null while unplugged. */
internal fun Context.currentPower(): Pair<Int, PlugType?> {
    val status = batteryStatus()
    val level = status?.batteryLevel()
        ?: getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return level to status?.plugType()
}

/** In percent, or null if the broadcast doesn't say. */
private fun Intent.batteryLevel(): Int? {
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level >= 0 && scale > 0) level * 100 / scale else null
}

/** Any power source counts, even if the battery is full and not charging. */
private fun Intent.isPluggedIn() = plugType() != null

/** Null while unplugged. */
@SuppressLint("InlinedApi") // Older versions never report a dock
private fun Intent.plugType(): PlugType? = when (getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
    0 -> null
    BatteryManager.BATTERY_PLUGGED_AC -> PlugType.AC
    BatteryManager.BATTERY_PLUGGED_USB -> PlugType.USB
    BatteryManager.BATTERY_PLUGGED_WIRELESS -> PlugType.WIRELESS
    BatteryManager.BATTERY_PLUGGED_DOCK -> PlugType.DOCK
    else -> PlugType.ANY
}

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
