package com.gowthamg.automaton.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.TimeZone

class CalendarLogicTest {
    private val min = 60_000L
    private val t = 1_000 * min
    private val starts = Trigger.CalendarEvent(atStart = true)
    private val ends = Trigger.CalendarEvent(atStart = false)
    private fun event(id: Long, from: Long, to: Long, title: String = "Standup") = Occurrence(id, from, to, title)
    private fun due(trigger: Trigger.CalendarEvent, now: Long, vararg events: Occurrence, since: Long = 0, handled: Set<String> = emptySet()) =
        dueEvents(trigger, events.toList(), since, handled, now).map { it.occurrence.eventId }

    @Test fun startsAndEndsAtTheirMoments() {
        val e = event(1, t, t + 30 * min)
        assertEquals(listOf(1L), due(starts, t, e))
        assertEquals(emptyList<Long>(), due(starts, t - 1, e))
        assertEquals(listOf(1L), due(ends, t + 30 * min, e))
    }
    @Test fun runsOnceAndNotBeforeSince() {
        val e = event(1, t, t + 30 * min)
        assertEquals(emptyList<Long>(), due(starts, t, e, handled = setOf("1:$t")))
        assertEquals(emptyList<Long>(), due(starts, t + min, e, since = t + 1))
    }
    @Test fun overdueByMoreThanFifteenMinutesIsMissed() {
        val e = event(1, t, t + 60 * min)
        assertEquals(listOf(1L), due(starts, t + 15 * min, e))
        assertEquals(emptyList<Long>(), due(starts, t + 16 * min, e))
    }
    @Test fun anEarlyStartStillRunsUntilTheEventBegins() {
        val early = Trigger.CalendarEvent(offset = 30)
        val e = event(1, t, t + 30 * min)
        assertEquals(listOf(1L), due(early, t - 10 * min, e))
    }
    @Test fun endWaitsForBackToBackAndOverlappingEvents() {
        val first = event(1, t, t + 30 * min)
        val second = event(2, t + 30 * min, t + 60 * min)
        assertEquals(emptyList<Long>(), due(ends, t + 30 * min, first, second))
        assertEquals(listOf(2L), due(ends, t + 60 * min, second))
        val other = event(3, t + 30 * min, t + 60 * min, "Lunch")
        assertEquals(listOf(1L), due(ends.copy(words = "stand"), t + 30 * min, first, other))
    }
    @Test fun ignoredAndUnmatchedEvents() {
        val e = event(1, t, t + min)
        listOf(e.copy(allDay = true), e.copy(cancelled = true), e.copy(declined = true), e.copy(free = true))
            .forEach { assertFalse(starts.matches(it)) }
        assertTrue(starts.copy(words = " STAND ").matches(e))
        assertFalse(starts.copy(calendar = "Work", account = "a").matches(e.copy(calendar = "Work", account = "b")))
    }
    @Test fun nextMomentIsStrictlyAfterNow() {
        val events = listOf(event(1, t, t + 30 * min))
        assertEquals(t + 30 * min, nextMoment(listOf(starts, ends), events, t))
        assertEquals(null, nextMoment(listOf(starts), events, t))
    }

    // Android saves an edited occurrence of a repeating event as another event
    @Test fun anEditedOccurrenceDoesNotRunAgain() {
        val before = event(1, t, t + 30 * min)
        val edited = before.copy(eventId = 2, originalId = 1, title = "Standup, room 2")
        assertEquals(emptyList<Long>(), due(starts, t + min, edited, handled = setOf(Due(before, t).key)))
        assertEquals(listOf(2L), due(starts, t + 5 * min, edited.copy(begin = t + 5 * min), handled = setOf(Due(before, t).key)))
    }

    @Test fun dataOnlyWithThePermission() {
        val e = Occurrence(1, t, t + min, "Standup", "Room 2")
        assertEquals("Room 2", calendarData(starts, e, null).getString("location"))
        assertEquals(t, calendarData(starts, e, Permissions(granted = setOf(Permission.CALENDAR))).getLong("startTime"))
        assertEquals(setOf("on", "offsetMinutes"), calendarData(starts, e, Permissions()).keys().asSequence().toSet())
    }

    @Test fun anEarlyMomentHasANegativeOffset() {
        val e = Occurrence(1, t, t + min, "Standup", "")
        val early = calendarData(starts.copy(offset = 10), e, null)
        assertEquals("start", early.getString("on"))
        assertEquals(-10, early.getInt("offsetMinutes"))
        assertEquals(10, calendarData(ends.copy(offset = 10), e, null).getInt("offsetMinutes"))
    }

    @Test fun aClockMovedAheadAndBackDoesNotRunAgain() {
        val day = 24 * 60 * min
        val e = event(1, t, t + 30 * min)
        val ran = CalendarProgress(0, emptySet()).after(listOf(Due(e, t).key), t)
        val ahead = ran.after(emptyList(), t + 2 * day)
        val back = ahead.at(t + min)
        assertEquals(emptyList<Long>(), due(starts, t + min, e, since = back.since, handled = back.handled))
    }
    @Test fun progressKeepsAMomentForADay() {
        val kept = CalendarProgress(0, emptySet()).after(listOf("1:$t"), t + min)
        assertEquals(setOf("1:$t"), kept.handled)
        assertEquals(t + min, null.at(t + min).since)
        assertEquals(t, CalendarProgress(t + min, emptySet()).at(t).since)
    }

    @Test fun allDayEventsCountOnlyWhenAsked() {
        val holiday = Occurrence(1, t, t + min, "Holiday", allDay = true, free = true)
        assertFalse(holiday.counts("", "", "", allDay = false))
        assertTrue(holiday.counts("", "", "holi", allDay = true))
        assertFalse(holiday.copy(declined = true).counts("", "", "", allDay = true))
        assertFalse(holiday.copy(allDay = false).counts("", "", "", allDay = true))
    }
    @Test fun anAllDayDateIsItsMidnightHere() {
        val day = 24 * 60 * min
        assertEquals(10 * day - 330 * min, localDate(10 * day, TimeZone.getTimeZone("GMT+05:30")))
        assertEquals(10 * day + 300 * min, localDate(10 * day, TimeZone.getTimeZone("GMT-05:00")))
    }
    @Test fun aFailedReadIsNotAnEmptyCalendar() {
        assertEquals(null, readOrNull<Int> { null })
        assertEquals(null, readOrNull<Int> { throw SecurityException() })
        assertEquals(listOf(1), readOrNull { listOf(1) })
    }
    @Test fun anAllDayDateWithDaylightSaving() {
        fun utc(date: String, hour: Int = 0) = LocalDate.parse(date).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        fun startsAt(date: String, zone: String) = localDate(utc(date), TimeZone.getTimeZone(zone))
        assertEquals(utc("2026-06-30", 22), startsAt("2026-07-01", "Europe/Berlin"))
        assertEquals(utc("2026-11-30", 23), startsAt("2026-12-01", "Europe/Berlin"))
        // In Havana midnight is skipped in March and happens twice in November: the day starts at the first moment it can
        assertEquals(utc("2026-03-08", 5), startsAt("2026-03-08", "America/Havana"))
        assertEquals(utc("2026-11-01", 4), startsAt("2026-11-01", "America/Havana"))
    }
}
