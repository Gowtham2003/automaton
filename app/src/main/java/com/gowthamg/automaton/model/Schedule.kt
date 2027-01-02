package com.gowthamg.automaton.model

import java.util.Calendar
import java.util.TimeZone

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
 * Whether the alarm set for [at], a start or one of the [ends], is to be an alarm clock, which phones don't
 * delay. An end follows the trigger it ends.
 */
fun isAlarmClock(
    triggers: List<Trigger>,
    ends: List<Pair<Trigger, Long>>,
    at: Long,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault()
): Boolean = ends.any { (trigger, end) -> end == at && trigger is Trigger.DailyTime && trigger.exact } ||
    at == nextAlarm(triggers, nowMs, zone) && isNextAlarmExact(triggers, nowMs, zone)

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
