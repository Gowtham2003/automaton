package com.gowthamg.automaton.model

import java.util.TimeZone

// When what a trigger began is over, so that a routine can put back what it changed.

/** Whether the trigger has an End, or can be given one. */
val Trigger.canEnd: Boolean
    get() = when (this) {
        is Trigger.Wifi, is Trigger.Bluetooth, is Trigger.Charger, is Trigger.Headphones, is Trigger.Vpn,
        is Trigger.UsbDevice, is Trigger.Screen, is Trigger.BatteryLevel, is Trigger.DailyTime, is Trigger.Sun -> true
        is Trigger.CalendarEvent -> atStart
        is Trigger.Manual, is Trigger.Share, is Trigger.NetworkChange, is Trigger.Interval, is Trigger.PhoneStart,
        is Trigger.Nfc, is Trigger.AppNotification, is Trigger.TextMessage -> false
    }

/** A time whose end the user hasn't chosen yet. */
val Trigger.needsUntil: Boolean
    get() = this is Trigger.DailyTime && until == null || this is Trigger.Sun && untilOffset == null

val Trigger.hasEnd: Boolean get() = canEnd && !needsUntil

/** Whether [change] ends what this trigger began. Battery, time and calendar triggers end in other ways. */
fun Trigger.isEndedBy(change: Trigger): Boolean = when (this) {
    is Trigger.Wifi -> change == copy(connected = !connected)
    is Trigger.Bluetooth -> change == copy(connected = !connected)
    is Trigger.Charger -> change == copy(connected = !connected)
    is Trigger.Headphones -> change == copy(connected = !connected)
    is Trigger.Vpn -> change == copy(connected = !connected)
    is Trigger.UsbDevice -> change == copy(connected = !connected)
    is Trigger.Screen -> change == Trigger.Screen(if (state == ScreenState.OFF) ScreenState.ON else ScreenState.OFF)
    else -> false
}

/** When a time [trigger] that started at [since] ends, or null for other triggers and those without an end. */
fun endAt(trigger: Trigger, since: Long, zone: TimeZone = TimeZone.getDefault()): Long? = when {
    trigger is Trigger.DailyTime && trigger.until != null ->
        nextDailyOccurrence(trigger.until / 60, trigger.until % 60, since, zone)
    trigger is Trigger.Sun && trigger.untilOffset != null -> {
        val other = if (trigger.event == SunEvent.SUNSET) SunEvent.SUNRISE else SunEvent.SUNSET
        // Near the poles the sun may not rise or set for weeks
        nextSunTime(trigger.copy(event = other, offset = trigger.untilOffset), since)
            ?.takeIf { it - since <= DAY_MS } ?: (since + DAY_MS)
    }
    else -> null
}

/** When each time trigger among those that started a routine ends. [starts] is as in [Held]. */
fun heldEnds(
    triggers: List<Trigger>, starts: Map<String, Long>, key: (Trigger) -> String, zone: TimeZone = TimeZone.getDefault()
): List<Pair<Trigger, Long>> = triggers.mapNotNull { trigger ->
    val since = if (trigger is Trigger.DailyTime || trigger is Trigger.Sun) starts[key(trigger)] else null
    since?.let { endAt(trigger, it, zone) }?.let { trigger to it }
}

/** The trigger that an alarm set for [dueAt] is to run, or null if the alarm was only for an end. */
fun startDue(triggers: List<Trigger>, dueAt: Long, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Trigger? =
    dueTrigger(triggers.filter { (lastOccurrence(it, nowMs, zone) ?: 0) >= dueAt }, nowMs, zone)

private const val DAY_MS = 24 * 60 * 60_000L
