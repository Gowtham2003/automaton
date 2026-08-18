package com.gowthamg.pulse

import android.net.NetworkCapabilities
import java.util.Calendar
import java.util.TimeZone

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

/** When the next of the daily triggers is due, or null if there are none. */
fun nextDailyAlarm(
    triggers: List<Trigger>,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Long? = triggers.filterIsInstance<Trigger.DailyTime>()
    .minOfOrNull { nextDailyOccurrence(it.hour, it.minute, nowMs, zone) }

/** The daily trigger an alarm firing at [nowMs] was for: the one whose time passed most recently. */
fun dueDailyTrigger(
    triggers: List<Trigger>,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Trigger.DailyTime? = triggers.filterIsInstance<Trigger.DailyTime>()
    .maxByOrNull { nextDailyOccurrence(it.hour, it.minute, nowMs, zone) }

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

/** Reports a value only when it differs from the previous one. */
class ChangeDetector<T>(private var last: T) {
    fun update(value: T): Boolean {
        if (value == last) return false
        last = value
        return true
    }
}

/** Network type as exposed to scripts; null means no network. */
fun networkTypeOf(caps: NetworkCapabilities?): String = when {
    caps == null -> "none"
    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)     -> "wifi"
    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
    else -> "other"
}
