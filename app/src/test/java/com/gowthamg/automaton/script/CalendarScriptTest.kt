package com.gowthamg.automaton.script

import com.gowthamg.automaton.model.NewEvent
import com.gowthamg.automaton.model.Occurrence
import com.gowthamg.automaton.model.WritableCalendar
import com.gowthamg.automaton.model.allDayRange
import com.gowthamg.automaton.model.chooseCalendar
import com.gowthamg.automaton.model.upcoming
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.TimeZone

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

class CalendarScriptTest {

    private fun event(title: String, begin: Long, end: Long, cancelled: Boolean = false, declined: Boolean = false) =
        Occurrence(1, begin, end, title, cancelled = cancelled, declined = declined)

    @Test fun listsWhatOverlapsTheTimeAhead() {
        val events = listOf(
            event("later", 30 * HOUR, 31 * HOUR),
            event("over", 5 * HOUR, 10 * HOUR),
            event("soon", 12 * HOUR, 13 * HOUR),
            event("going on", 9 * HOUR, 11 * HOUR),
            event("cancelled", 12 * HOUR, 13 * HOUR, cancelled = true),
            event("declined", 12 * HOUR, 13 * HOUR, declined = true),
            event("after", 34 * HOUR, 35 * HOUR)
        )
        assertEquals(listOf("going on", "soon", "later"), upcoming(events, 10 * HOUR, 34 * HOUR).map { it.title })
    }

    private val india = TimeZone.getTimeZone("Asia/Kolkata")
    /** Midnight in India on the 2nd day of 1970. */
    private val midnight = DAY - 5 * HOUR - HOUR / 2

    @Test fun anAllDayEventCoversTheDaysItTouches() {
        fun range(start: Long, end: Long?) = allDayRange(start, end, india)
        assertEquals(DAY to 2 * DAY, range(midnight + 9 * HOUR, null))
        assertEquals(DAY to 2 * DAY, range(midnight + 9 * HOUR, midnight + 9 * HOUR))
        // A midnight end is where the day before it stops
        assertEquals(DAY to 2 * DAY, range(midnight, midnight + DAY))
        assertEquals(DAY to 3 * DAY, range(midnight, midnight + DAY + 17 * HOUR))
    }

    private fun calendar(id: Long, name: String, primary: Boolean = false) = WritableCalendar(id, name, primary)

    @Test fun choosesTheCalendarForANewEvent() {
        val calendars = listOf(calendar(1, "Work"), calendar(2, "me@example.com", primary = true), calendar(3, "Home"))
        assertEquals(2, chooseCalendar(calendars, null).id)
        assertEquals(1, chooseCalendar(calendars, "work").id)
        assertEquals(1, chooseCalendar(calendars.filterNot { it.primary }, null).id)
        assertThrows(IllegalStateException::class.java) { chooseCalendar(calendars, "Birthdays") }
        assertThrows(IllegalStateException::class.java) { chooseCalendar(emptyList(), null) }
    }

    private fun read(json: String) = Args(JSONObject(json)).let { args -> args.newEvent().also { args.finish() } }

    @Test fun readsANewEvent() {
        assertEquals(NewEvent("Dentist", 1000, null), read("{title: 'Dentist', startTime: 1000}"))
        assertEquals(
            NewEvent("t", 1000, 2000, "here", "bring it", "Work", allDay = true),
            read("{title: 't', startTime: 1000, endTime: 2000, location: 'here', text: 'bring it', calendar: 'Work', allDay: true}")
        )
    }

    @Test fun refusesWhatIsNotAnEvent() {
        listOf(
            "{title: 't'}", "{startTime: 1000}", "{title: '', startTime: 1000}",
            // A Date arrives as text
            "{title: 't', startTime: '2027-01-02T09:00:00.000Z'}",
            "{title: 't', startTime: null}", "{title: 't', startTime: 2000, endTime: 1000}",
            "{title: 't', startTime: 1000, guests: 'a@example.com'}"
        ).forEach { assertThrows(it, IllegalArgumentException::class.java) { read(it) } }
    }
}
