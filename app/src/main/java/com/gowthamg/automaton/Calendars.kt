package com.gowthamg.automaton

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances

// Reading the phone's calendar, and the one alarm behind the calendar triggers.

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
