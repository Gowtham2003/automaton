package com.gowthamg.automaton.model

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.TimeZone

// What calendar triggers run and when, kept free of system services so it can be unit tested on the JVM.
/** One occurrence of a calendar event; a repeating event has many. */
data class Occurrence(
    val eventId: Long,
    val begin: Long,
    val end: Long,
    val title: String = "",
    val location: String = "",
    val calendar: String = "",
    val account: String = "",
    val allDay: Boolean = false,
    val cancelled: Boolean = false,
    val declined: Boolean = false,
    val free: Boolean = false,
    /** The repeating event that this is an edited occurrence of. */
    val originalId: Long? = null
)

/** What scripts are told is ahead: everything going on or starting between [now] and [until]. */
fun upcoming(events: List<Occurrence>, now: Long, until: Long): List<Occurrence> =
    events.filter { !it.cancelled && !it.declined && it.begin < until && (it.end > now || it.begin >= now) }
        .sortedBy { it.begin }

/** An event a script adds. */
data class NewEvent(
    val title: String,
    val startTime: Long,
    val endTime: Long?,
    val location: String = "",
    val text: String = "",
    /** A calendar's name, or null for the main one. */
    val calendar: String? = null,
    val allDay: Boolean = false
)

/**
 * The start and end Android wants for an all-day event: UTC midnights, from the day of [start] to the day that
 * has the last moment before [end].
 */
fun allDayRange(start: Long, end: Long?, zone: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
    fun day(time: Long) = Instant.ofEpochMilli(time).atZone(zone.toZoneId()).toLocalDate()
    fun utcMidnight(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val last = if (end == null || end <= start) day(start) else day(end - 1)
    return utcMidnight(day(start)) to utcMidnight(last.plusDays(1))
}

data class WritableCalendar(val id: Long, val name: String, val primary: Boolean)

/** The calendar with this [name], or without one the phone's main calendar. */
fun chooseCalendar(calendars: List<WritableCalendar>, name: String?): WritableCalendar {
    val named = if (name == null) calendars else calendars.filter { it.name.equals(name, ignoreCase = true) }
    return checkNotNull(named.firstOrNull { it.primary } ?: named.firstOrNull()) {
        if (name == null) "There is no calendar that events can be added to"
        else "There is no calendar named \"$name\" that events can be added to"
    }
}

/** A trigger's moment for an occurrence. */
data class Due(val occurrence: Occurrence, val moment: Long) {
    /** Tells what has run. An event moved to another time has another one. */
    val key get() = "${occurrence.originalId ?: occurrence.eventId}:$moment"
}

/** A moment this much overdue still runs. */
const val CALENDAR_OVERDUE_MS = 15 * 60_000L

fun Trigger.CalendarEvent.matches(o: Occurrence): Boolean = o.counts(calendar, account, words, allDay = false)

/**
 * Whether a trigger or condition with these choices looks at this occurrence. An empty [calendar] is any.
 * All-day events count only if [allDay], and then also ones marked free, as holidays often are.
 */
fun Occurrence.counts(calendar: String, account: String, words: String, allDay: Boolean): Boolean =
    !cancelled && !declined && (if (this.allDay) allDay else !free) &&
        (calendar.isEmpty() || calendar == this.calendar && account == this.account) &&
        title.contains(words.trim(), ignoreCase = true)

/** What [read] found, or null if it failed, which isn't the same as finding nothing. */
fun <T> readOrNull(read: () -> List<T>?): List<T>? = try {
    read()
} catch (e: RuntimeException) {
    // Whatever the calendar's provider throws
    null
}

/** Android gives an all-day event as midnight UTC. This is the start of the same date in [zone]. */
fun localDate(utcMidnight: Long, zone: TimeZone = TimeZone.getDefault()): Long =
    Instant.ofEpochMilli(utcMidnight).atZone(ZoneOffset.UTC).toLocalDate()
        .atStartOfDay(zone.toZoneId()).toInstant().toEpochMilli()

private fun Trigger.CalendarEvent.momentOf(o: Occurrence): Long =
    if (atStart) o.begin - offset * 60_000L else o.end + offset * 60_000L

/**
 * What [trigger] should run at [now], oldest first: moments from [since] on that aren't in [handled] and aren't
 * too old. An early start is never too old before the event begins. An end waits while another matching event
 * is going on, also one that begins as this one ends.
 */
fun dueEvents(
    trigger: Trigger.CalendarEvent, events: List<Occurrence>, since: Long, handled: Set<String>, now: Long
): List<Due> {
    val matching = events.filter { trigger.matches(it) }
    return matching.map { Due(it, trigger.momentOf(it)) }
        .filter { (event, moment) ->
            moment in since..now &&
                (now - moment <= CALENDAR_OVERDUE_MS || trigger.atStart && now < event.begin) &&
                (trigger.atStart || matching.none { it !== event && it.begin <= moment && moment < it.end })
        }
        .filterNot { it.key in handled }
        .sortedBy { it.moment }
}

/** Whether what a start of this trigger began is still going on: a matching event, early start included. */
fun Trigger.CalendarEvent.isOn(events: List<Occurrence>, now: Long): Boolean =
    events.any { matches(it) && now >= it.begin - offset * 60_000L && now < it.end }

/** When the next matching event ends, or null. */
fun nextEnd(trigger: Trigger.CalendarEvent, events: List<Occurrence>, now: Long): Long? =
    events.filter { trigger.matches(it) && it.end > now }.minOfOrNull { it.end }

/** What a routine's calendar triggers have run: moments from [since] on that aren't in [handled] are still to run. */
data class CalendarProgress(val since: Long, val handled: Set<String>)

/** The progress to go by at [now]. There is none for a new routine, and nothing before [now] is run for it. */
fun CalendarProgress?.at(now: Long) =
    // Also if the clock was set back
    CalendarProgress(minOf(this?.since ?: now, now), this?.handled.orEmpty())

/** Adds what [ran] now. Moments are forgotten after a day, and [since] moves along, or a clock set back would run them again. */
fun CalendarProgress.after(ran: List<String>, now: Long) = CalendarProgress(
    maxOf(since, now - HANDLED_MS),
    // A key ends in its time
    (handled + ran).filter { it.substringAfter(':').toLong() > now - HANDLED_MS }.toSet()
)

private const val HANDLED_MS = 24 * 60 * 60_000L

/** The first moment after [now] that any of these triggers has, or null. */
fun nextMoment(triggers: List<Trigger.CalendarEvent>, events: List<Occurrence>, now: Long): Long? =
    triggers.flatMap { trigger -> events.filter { trigger.matches(it) }.map { trigger.momentOf(it) } }
        .filter { it > now }
        .minOrNull()

/**
 * What `atm.context.trigger` has of an event. As with notifications, an imported script needs the permission to
 * see what it says.
 */
fun calendarData(trigger: Trigger.CalendarEvent, o: Occurrence, permissions: Permissions?): JSONObject {
    val data = JSONObject()
        .put("on", if (trigger.atStart) "start" else "end")
        // Negative is early. A start's offset counts backwards.
        .put("offsetMinutes", if (trigger.atStart) -trigger.offset else trigger.offset)
    if (permissions != null && Permission.CALENDAR !in permissions) return data
    return data.put("title", o.title)
        .put("location", o.location)
        .put("startTime", o.begin)
        .put("endTime", o.end)
}
