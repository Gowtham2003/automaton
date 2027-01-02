package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.ShownNotification
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.UNREADABLE_SSID

/** Turns "condition is met" readings into one event per transition from unmet to met. */
class EdgeDetector {
    private val met = mutableSetOf<String>()

    /** Record the current state without reporting an event. */
    fun prime(id: String, isMet: Boolean) {
        if (isMet) met.add(id) else met.remove(id)
    }

    /** Returns true only when the condition has just become met. */
    fun update(id: String, isMet: Boolean): Boolean =
        if (isMet) met.add(id) else { met.remove(id); false }

    fun remove(id: String) { met.remove(id) }
}

/** The triggers to fire when the power source goes from [old] to [new], each null while unplugged. */
fun chargerTriggers(old: PlugType?, new: PlugType?): List<Trigger.Charger> {
    fun powers(current: PlugType?, source: PlugType) =
        current != null && (source == PlugType.ANY || source == current)
    return PlugType.entries.filter { powers(old, it) != powers(new, it) }.map { Trigger.Charger(powers(new, it), it) }
}

/**
 * Which triggers a change runs: [matches] says which ones it is about, and each enabled routine runs for at most
 * one of them. Connecting and disconnecting are changes of their own, such as when one Wi-Fi network is left for
 * another. Of two for the same change, the one that says more wins, such as a named network over any network.
 */
fun List<Automation>.runsFor(matches: (Trigger) -> Boolean): List<Pair<Automation, Trigger>> =
    filter { it.enabled }.flatMap { automation ->
        automation.triggers.filter(matches).groupBy { it.connection }.values
            .map { alike -> automation to alike.maxBy { it.detail } }
    }

/** Whether a trigger is about connecting or disconnecting, where one change can be both. */
private val Trigger.connection
    get() = when (this) {
        is Trigger.Wifi -> connected
        is Trigger.Charger -> connected
        else -> null
    }

/** How much a trigger names of what it waits for. */
private val Trigger.detail
    get() = when (this) {
        is Trigger.Wifi -> if (ssid.isEmpty()) 0 else 1
        is Trigger.Charger -> if (source == PlugType.ANY) 0 else 1
        is Trigger.Bluetooth -> if (address.isEmpty()) 0 else 1
        is Trigger.AppNotification -> listOf(app, words).count { it.isNotBlank() }
        is Trigger.TextMessage -> if (any) 0 else listOf(from, words).count { it.isNotBlank() }
        else -> 0
    }

/** The script's `source`: what [trigger] is about, or null if Android doesn't say which kind it is. */
fun sourceKey(trigger: Trigger.Charger, old: PlugType?, new: PlugType?): String? =
    (if (trigger.connected) new else old)?.takeIf { it != PlugType.ANY }?.key

/** Reports a value only when it differs from the previous one. */
class ChangeDetector<T>(last: T) {
    var last = last
        private set

    fun update(value: T): Boolean {
        if (value == last) return false
        last = value
        return true
    }
}

/**
 * Turns the current Wi-Fi network into the triggers to fire. It is given a name, null for no Wi-Fi,
 * or [UNREADABLE_SSID] for a network whose name Android doesn't let us see.
 */
class WifiTracker {
    private var hasReading = false
    private var current: String? = null

    fun update(ssid: String?): List<Trigger.Wifi> {
        val before = current
        // Losing sight of the name doesn't mean the network was left
        current = if (ssid == UNREADABLE_SSID && before != null) before else ssid
        if (!hasReading) {
            hasReading = true
            return emptyList()
        }
        val after = current
        return buildList {
            if (before == after) return@buildList
            // Seeing the name of the network we were already on isn't a change
            if (before == UNREADABLE_SSID && after != null) return@buildList
            if (!before.isNullOrEmpty()) add(Trigger.Wifi(before, connected = false))
            if (before == null || after == null) add(Trigger.Wifi("", connected = after != null))
            if (!after.isNullOrEmpty()) add(Trigger.Wifi(after, connected = true))
        }
    }

}

/**
 * Turns the links that Bluetooth devices make and lose into one change per device. A device can have
 * two links, classic and low energy, and is connected while it has either.
 */
class BluetoothTracker {
    private val links = mutableMapOf<String, Set<Int>>()
    private val reported = mutableMapOf<String, Boolean>()

    fun record(address: String, transport: Int, connected: Boolean) {
        // Before its first change a device was in the other state, such as connected before Automaton started
        reported.putIfAbsent(address, !connected)
        val before = links[address].orEmpty()
        links[address] = if (connected) before + transport else before - transport
    }

    /** For when Bluetooth is turned off. Returns the devices that were connected. */
    fun recordAllGone(): List<String> {
        val gone = links.filterValues { it.isNotEmpty() }.keys.toList()
        gone.forEach { links[it] = emptySet() }
        return gone
    }

    /** Whether any device is connected. */
    val anyLinked get() = links.values.any { it.isNotEmpty() }

    /** Call once the device's links have settled. Returns whether it is connected, or null if that isn't new. */
    fun settle(address: String): Boolean? {
        val connected = !links[address].isNullOrEmpty()
        return if (reported.put(address, connected) == connected) null else connected
    }
}

/** Apps often show a notification again without changing what it says, which isn't a new one. */
class NotificationTracker {
    private val shown = mutableMapOf<String, ShownNotification>()

    /** Whether this is new, or says something else than before. */
    fun update(key: String, notification: ShownNotification): Boolean = shown.put(key, notification) != notification

    fun remove(key: String) { shown.remove(key) }
}
