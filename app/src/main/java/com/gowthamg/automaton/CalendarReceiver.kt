package com.gowthamg.automaton

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.gowthamg.automaton.phone.setCalendarAlarm

/** The alarm for the next calendar moment. */
class CalendarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            context.startForegroundService(
                Intent(context, AutomationService::class.java).setAction(AutomationService.ACTION_CALENDAR)
            )
        } catch (e: IllegalStateException) {
            // As for other alarms, Android may refuse this; without a new alarm the next event would be missed too
            Log.w("Automaton", "Couldn't start for a calendar alarm", e)
            context.setCalendarAlarm(System.currentTimeMillis() + RETRY_MS)
        }
    }

    private companion object {
        const val RETRY_MS = 5 * 60_000L
    }
}
