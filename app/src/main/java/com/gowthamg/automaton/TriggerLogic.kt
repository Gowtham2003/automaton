package com.gowthamg.automaton

import android.net.NetworkCapabilities
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

// Decision logic for triggers, kept free of system services so it can be unit tested on the JVM.

/** Next time strictly after [nowMs] at which the wall clock in [zone] reads [hour]:[minute]. */
fun nextDailyOccurrence(
    hour: Int,
    minute: Int,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Long = Calendar.getInstance(zone).apply {
    timeInMillis = nowMs
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    if (timeInMillis <= nowMs) add(Calendar.DAY_OF_YEAR, 1)
}.timeInMillis

/**
 * Next time strictly after [nowMs] at which the wall clock in [zone] is a multiple of [minutes]
 * past midnight. It depends only on the clock, so setting the alarm again doesn't delay it.
 */
fun nextIntervalOccurrence(minutes: Int, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Long {
    val step = minutes * 60_000L
    val nextLocal = ((nowMs + zone.getOffset(nowMs)) / step + 1) * step
    val next = nextLocal - zone.getOffset(nowMs)
    // If the clocks change before then, long intervals follow the new time; short ones just keep going
    val adjusted = nextLocal - zone.getOffset(next)
    return if (minutes > 60 && adjusted > nowMs) adjusted else next
}

/** When the next of the time-based triggers is due, or null if there are none. */
fun nextAlarm(
    triggers: List<Trigger>,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Long? = triggers.mapNotNull {
    when (it) {
        is Trigger.DailyTime -> nextDailyOccurrence(it.hour, it.minute, nowMs, zone)
        is Trigger.Interval -> nextIntervalOccurrence(it.minutes, nowMs, zone)
        is Trigger.Sun -> nextSunTime(it, nowMs)
        else -> null
    }
}.minOrNull()

/** Whether the alarm that [nextAlarm] gives is for a trigger the user wants exactly on time. */
fun isNextAlarmExact(
    triggers: List<Trigger>,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Boolean {
    val exact = triggers.filter { it is Trigger.DailyTime && it.exact }
    return exact.isNotEmpty() && nextAlarm(exact, nowMs, zone) == nextAlarm(triggers, nowMs, zone)
}

/**
 * The trigger an alarm firing at [nowMs] was for: the one whose time passed most recently. A daily
 * trigger wins a tie, since a repeating one comes round again sooner.
 */
fun dueTrigger(
    triggers: List<Trigger>,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Trigger? = triggers.mapNotNull { trigger -> lastOccurrence(trigger, nowMs, zone)?.let { trigger to it } }
    .sortedBy { it.first !is Trigger.DailyTime }
    .maxByOrNull { it.second }?.first

/**
 * The trigger to run now because the alarm set for [dueAt] still hasn't arrived, or null. Phones can
 * hold alarms back for minutes, and setting the next one would drop it. After [MAX_OVERDUE_MS] it is
 * too late, for example because the phone was off.
 */
fun overdueTrigger(
    triggers: List<Trigger>,
    dueAt: Long,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Trigger? = if (nowMs - dueAt !in 0..MAX_OVERDUE_MS) null else {
    // The triggers or the time zone may have changed since it was set
    dueTrigger(triggers.filter { lastOccurrence(it, nowMs, zone) == dueAt }, nowMs, zone)
}

private const val MAX_OVERDUE_MS = 15 * 60_000L

/** The latest time up to [nowMs] that a time-based [trigger] was set for, or null for other triggers. */
fun lastOccurrence(trigger: Trigger, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Long? = when (trigger) {
    is Trigger.DailyTime -> Calendar.getInstance(zone).apply {
        timeInMillis = nextDailyOccurrence(trigger.hour, trigger.minute, nowMs, zone)
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis
    is Trigger.Interval -> {
        val step = trigger.minutes * 60_000L
        val offset = zone.getOffset(nowMs)
        (nowMs + offset) / step * step - offset
    }
    is Trigger.Sun -> lastSunTime(trigger, nowMs)
    else -> null
}

fun Trigger.BatteryLevel.isMet(level: Int): Boolean = when (condition) {
    BatteryCondition.BELOW -> level < threshold
    BatteryCondition.ABOVE -> level > threshold
}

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
 * Which of the [fired] charger triggers a routine with these triggers runs for: at most one for connecting and one
 * for disconnecting, the one that names a source if it has that too.
 */
fun List<Trigger>.runsFor(fired: List<Trigger.Charger>): List<Trigger.Charger> =
    fired.filter { it in this }.groupBy { it.connected }.values.map { it.last() }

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
 * or [UNREADABLE] for a network whose name Android doesn't let us see.
 */
class WifiTracker {
    private var hasReading = false
    private var current: String? = null

    fun update(ssid: String?): List<Trigger.Wifi> {
        val before = current
        // Losing sight of the name doesn't mean the network was left
        current = if (ssid == UNREADABLE && before != null) before else ssid
        if (!hasReading) {
            hasReading = true
            return emptyList()
        }
        val after = current
        return buildList {
            if (before == after) return@buildList
            // Seeing the name of the network we were already on isn't a change
            if (before == UNREADABLE && after != null) return@buildList
            if (!before.isNullOrEmpty()) add(Trigger.Wifi(before, connected = false))
            if (before == null || after == null) add(Trigger.Wifi("", connected = after != null))
            if (!after.isNullOrEmpty()) add(Trigger.Wifi(after, connected = true))
        }
    }

    companion object {
        const val UNREADABLE = ""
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

    /** Call once the device's links have settled. Returns whether it is connected, or null if that isn't new. */
    fun settle(address: String): Boolean? {
        val connected = !links[address].isNullOrEmpty()
        return if (reported.put(address, connected) == connected) null else connected
    }
}

/** What another app's notification says. */
data class ShownNotification(
    /** Package name. */
    val app: String,
    val title: String,
    val text: String,
    /** When the message in it was sent, or 0 if it isn't a chat. Tells the same words sent twice apart. */
    val sentAt: Long = 0
)

/** Apps often show a notification again without changing what it says, which isn't a new one. */
class NotificationTracker {
    private val shown = mutableMapOf<String, ShownNotification>()

    /** Whether this is new, or says something else than before. */
    fun update(key: String, notification: ShownNotification): Boolean = shown.put(key, notification) != notification

    fun remove(key: String) { shown.remove(key) }
}

/** The trigger's `type` in scripts and packages. */
val Trigger.scriptType: String
    get() = when (this) {
        is Trigger.Manual -> "manual"
        is Trigger.Share -> "share"
        is Trigger.NetworkChange -> "network"
        is Trigger.Wifi -> "wifi"
        is Trigger.DailyTime -> "dailyTime"
        is Trigger.Sun -> "sun"
        is Trigger.Interval -> "interval"
        is Trigger.PhoneStart -> "start"
        is Trigger.BatteryLevel -> "battery"
        is Trigger.Charger -> "charger"
        is Trigger.Vpn -> "vpn"
        is Trigger.UsbDevice -> "usb"
        is Trigger.Screen -> "screen"
        is Trigger.Headphones -> "headphones"
        is Trigger.Bluetooth -> "bluetooth"
        is Trigger.Nfc -> "nfc"
        is Trigger.AppNotification -> "notification"
        is Trigger.CalendarEvent -> "calendar"
    }

/**
 * `atm.context.trigger`: what every run is told, with the [data] of its trigger. What has no value is left out,
 * apart from shared text, which a script can count on.
 */
fun triggerInput(type: String, label: String, time: Long, scheduledAt: Long?, data: JSONObject): JSONObject {
    val input = JSONObject().put("type", type).put("label", label).put("time", time)
        .putOpt("scheduledTime", scheduledAt)
    data.keys().forEach { key ->
        val value = data.get(key)
        if (value != "" || type == "share" && key == "text") input.put(key, value)
    }
    return input
}

/**
 * What `atm.context.trigger` has of a notification from the app called [appName]. An imported script only sees what
 * it says with the permission for that, since the user can add this trigger to any plugin.
 */
fun notificationData(shown: ShownNotification, appName: String, permissions: Permissions?): JSONObject =
    if (permissions != null && Permission.READ_NOTIFICATIONS !in permissions) JSONObject() else JSONObject()
        .put("appName", appName)
        .put("packageName", shown.app)
        .put("title", shown.title)
        .put("text", shown.text)

/** The name in an Android SSID, which is in quotes unless it isn't text or can't be read. */
fun ssidName(raw: String?): String = when {
    raw == null || raw == "<unknown ssid>" -> WifiTracker.UNREADABLE
    raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"') -> raw.substring(1, raw.length - 1).trim()
    else -> raw
}

private val LINK = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)

/** The first web address in [text] without the punctuation after it, or "". Apps often share a link inside a sentence. */
fun firstLink(text: String): String {
    var link = LINK.find(text)?.value ?: return ""
    while (link.last() in ".,;:!?'" || link.last() == ')' && link.count { it == ')' } > link.count { it == '(' }) {
        link = link.dropLast(1)
    }
    return link
}

/** What `atm.context.trigger` has of text shared to Automaton. */
fun sharedData(text: String, title: String): JSONObject = JSONObject()
    .put("text", text)
    .put("url", firstLink(text))
    .put("title", title)

/** Short enough for a toast, which Android cuts off after two lines. */
fun failureMessage(name: String, error: String): String = "$name failed: ${error.trim().lineSequence().first()}"

/** Network type as exposed to scripts; null means no network. */
fun networkTypeOf(caps: NetworkCapabilities?): String = when {
    caps == null -> "none"
    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)     -> "wifi"
    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
    else -> "other"
}

/**
 * The other triggers that take their Wi-Fi network from the one at [index], so that a routine for joining and
 * leaving one network asks for it once. Only the first Wi-Fi trigger leads, so a later one can still be given
 * another network. It takes along those for the opposite change that have the same network as it has now.
 */
fun List<Trigger>.sharingWifiName(index: Int): List<Int> {
    val lead = getOrNull(index) as? Trigger.Wifi ?: return emptyList()
    if (indexOfFirst { it is Trigger.Wifi } != index) return emptyList()
    return indices.filter { i ->
        val other = this[i]
        other is Trigger.Wifi && other.connected != lead.connected && other.ssid == lead.ssid
    }
}

// What started a run: the displayName of its trigger

internal val EVENT_MANUAL = Trigger.Manual.displayName

/** The run was started by another routine, not by a trigger. */
internal const val EVENT_ROUTINE = "routine"

/** The most routines one can start after another, counting the first. */
private const val MAX_CHAIN = 3

/**
 * The routine a script asks to run by its ID or name, as [wanted]. [chain] has the IDs of the routines that led to
 * the script, ending with its own, and is empty for the Playground. Throws with what keeps it from running, which
 * also makes a loop of routines impossible.
 */
internal fun routineToRun(automations: List<Automation>, wanted: String, chain: List<String>): Automation {
    val target = automations.firstOrNull { it.id == wanted } ?: run {
        val named = automations.filter { it.name.equals(wanted, ignoreCase = true) }
        check(named.size < 2) { "More than one routine is called “$wanted”" }
        checkNotNull(named.firstOrNull()) {
            if (runCatching { UUID.fromString(wanted) }.isSuccess) "The routine to run was deleted"
            else "There is no routine called “$wanted”"
        }
    }
    check(target.id != chain.lastOrNull()) { "A routine can't run itself" }
    check(target.id !in chain) { "“${target.name}” already ran in this chain of routines, so it would loop" }
    check(chain.size < MAX_CHAIN) { "Routines can only run each other $MAX_CHAIN deep" }
    check(target.enabled) { "“${target.name}” is turned off" }
    return target
}

/** Runs the user just started by choosing the automation, so its conditions don't matter. */
internal val USER_EVENTS = setOf(EVENT_MANUAL, Trigger.Share.displayName)

internal val SCREEN_EVENTS = ScreenState.entries.map { Trigger.Screen(it).displayName }.toSet()

/** Runs that follow something the user just did with the phone, so they should see the result. */
internal val SEEN_EVENTS = USER_EVENTS + Trigger.Nfc("", "").displayName
