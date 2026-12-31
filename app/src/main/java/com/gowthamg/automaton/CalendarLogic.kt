package com.gowthamg.automaton

import org.json.JSONObject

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

/** A trigger's moment for an occurrence. */
data class Due(val occurrence: Occurrence, val moment: Long) {
    /** Tells what has run. An event moved to another time has another one. */
    val key get() = "${occurrence.originalId ?: occurrence.eventId}:$moment"
}

/** A moment this much overdue still runs. */
const val CALENDAR_OVERDUE_MS = 15 * 60_000L

fun Trigger.CalendarEvent.matches(o: Occurrence): Boolean =
    !(o.allDay || o.cancelled || o.declined || o.free) &&
        (calendar.isEmpty() || calendar == o.calendar && account == o.account) &&
        o.title.contains(words.trim(), ignoreCase = true)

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

/** `context.data` for an event. As with notifications, an imported script needs the permission to see it. */
fun calendarData(o: Occurrence, permissions: Permissions?): JSONObject =
    if (permissions != null && Permission.CALENDAR !in permissions) JSONObject() else JSONObject()
        .put("title", o.title)
        .put("location", o.location)
        .put("start", o.begin)
        .put("end", o.end)
