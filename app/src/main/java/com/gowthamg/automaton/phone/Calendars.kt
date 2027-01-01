package com.gowthamg.automaton.phone

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import com.gowthamg.automaton.CalendarReceiver
import com.gowthamg.automaton.model.NewEvent
import com.gowthamg.automaton.model.Occurrence
import com.gowthamg.automaton.model.WritableCalendar
import com.gowthamg.automaton.model.allDayRange
import com.gowthamg.automaton.model.chooseCalendar
import com.gowthamg.automaton.model.localDate
import com.gowthamg.automaton.model.readOrNull
import com.gowthamg.automaton.model.upcoming
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 24 * HOUR_MS

// Reading and adding to the phone's calendar, and the one alarm behind the calendar triggers.

fun Context.canReadCalendar() =
    checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

/**
 * The occurrences that overlap [from] to [to] in the calendars shown on the phone, or null if they couldn't be
 * read. Not for the main thread.
 */
fun Context.readOccurrences(from: Long, to: Long): List<Occurrence>? = readOrNull {
    if (!canReadCalendar()) return@readOrNull null
    val uri = Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, from)
        ContentUris.appendId(it, to)
    }.build()
    val columns = arrayOf(
        Instances.EVENT_ID, Instances.BEGIN, Instances.END, Instances.TITLE, Instances.EVENT_LOCATION,
        Instances.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Instances.ALL_DAY, Instances.STATUS,
        Instances.SELF_ATTENDEE_STATUS, Instances.AVAILABILITY, Instances.ORIGINAL_ID
    )
    contentResolver.query(uri, columns, "${Calendars.VISIBLE} = 1", null, null)?.use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val allDay = cursor.getInt(7) == 1
                fun time(column: Int) = cursor.getLong(column).let { if (allDay) localDate(it) else it }
                add(
                    Occurrence(
                        eventId = cursor.getLong(0),
                        begin = time(1),
                        end = time(2),
                        title = cursor.getString(3).orEmpty(),
                        location = cursor.getString(4).orEmpty(),
                        calendar = cursor.getString(5).orEmpty(),
                        account = cursor.getString(6).orEmpty(),
                        allDay = allDay,
                        cancelled = !cursor.isNull(8) && cursor.getInt(8) == Events.STATUS_CANCELED,
                        declined = cursor.getInt(9) == Attendees.ATTENDEE_STATUS_DECLINED,
                        free = cursor.getInt(10) == Events.AVAILABILITY_FREE,
                        originalId = if (cursor.isNull(11)) null else cursor.getLong(11)
                    )
                )
            }
        }
    }
}

/** The name and account of each calendar shown on the phone. Not for the main thread. */
fun Context.readCalendars(): List<Pair<String, String>> {
    if (!canReadCalendar()) return emptyList()
    val columns = arrayOf(Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME)
    return contentResolver.query(Calendars.CONTENT_URI, columns, "${Calendars.VISIBLE} = 1", null, null)?.use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.getString(0).orEmpty() to cursor.getString(1).orEmpty()) }
    }.orEmpty().distinct().sortedBy { it.first.lowercase() }
}

/** What atm.calendar.events() answers. Not for the main thread. */
fun Context.upcomingEvents(hours: Int, now: Long = System.currentTimeMillis()): JSONArray {
    check(canReadCalendar()) { "Automaton isn't allowed to read your calendar" }
    val until = now + hours * HOUR_MS
    // All-day events are kept at UTC midnights, so ask for a day more on both sides and pick afterwards
    val events = checkNotNull(readOccurrences(now - DAY_MS, until + DAY_MS)) { "The calendar couldn't be read" }
    return JSONArray(
        upcoming(events, now, until).map {
            JSONObject().put("title", it.title).put("startTime", it.begin).put("endTime", it.end)
                .put("location", it.location).put("allDay", it.allDay).put("calendar", it.calendar)
        }
    )
}

/** Not for the main thread. */
fun Context.insertEvent(event: NewEvent) {
    val canWrite = checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    check(canReadCalendar() && canWrite) { "Automaton isn't allowed to change your calendar" }
    val (start, end) = if (event.allDay) {
        allDayRange(event.startTime, event.endTime)
    } else {
        event.startTime to (event.endTime ?: (event.startTime + HOUR_MS))
    }
    val values = ContentValues().apply {
        put(Events.CALENDAR_ID, chooseCalendar(writableCalendars(), event.calendar).id)
        put(Events.TITLE, event.title)
        put(Events.DTSTART, start)
        put(Events.DTEND, end)
        put(Events.ALL_DAY, if (event.allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (event.allDay) "UTC" else TimeZone.getDefault().id)
        put(Events.EVENT_LOCATION, event.location)
        put(Events.DESCRIPTION, event.text)
    }
    checkNotNull(contentResolver.insert(Events.CONTENT_URI, values)) { "The event couldn't be added" }
}

private fun Context.writableCalendars(): List<WritableCalendar> {
    val columns = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.IS_PRIMARY)
    val writable = "${Calendars.VISIBLE} = 1 AND " +
        "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}"
    return contentResolver.query(Calendars.CONTENT_URI, columns, writable, null, Calendars._ID)?.use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(WritableCalendar(cursor.getLong(0), cursor.getString(1).orEmpty(), cursor.getInt(2) == 1))
            }
        }
    }.orEmpty()
}

/** Sets the calendar alarm for [at], replacing the one there was, or cancels it if [at] is null. */
fun Context.setCalendarAlarm(at: Long?) {
    val manager = getSystemService(AlarmManager::class.java)
    val pi = PendingIntent.getBroadcast(
        this, 0, Intent(this, CalendarReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    when {
        at == null -> manager.cancel(pi)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms() ->
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}
