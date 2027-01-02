package com.gowthamg.automaton.triggers

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import com.gowthamg.automaton.AlarmReceiver
import com.gowthamg.automaton.AutomationService
import com.gowthamg.automaton.MainActivity
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.heldEnds
import com.gowthamg.automaton.model.isNextAlarmExact
import com.gowthamg.automaton.model.nextAlarm
import com.gowthamg.automaton.store.HeldStore
import com.gowthamg.automaton.store.startKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The alarms behind daily and repeat triggers. Apart from [com.gowthamg.automaton.triggers.AlarmSource], because [AlarmReceiver] sets the
 * next one itself when Android doesn't let it start the service.
 */
class Alarms(private val context: Context) {

    /** The time each alarm is set for, to tell an early or overdue one. */
    private val times = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(AlarmManager::class.java)

    fun timeSet(id: String): Long? = times.getLong(id, 0).takeIf { it > 0 }

    /** Each automation has at most one alarm, set for the earliest of its daily and repeat triggers. */
    fun schedule(automation: Automation) {
        val now = System.currentTimeMillis()
        // Ends that are due are ended by AlarmSource, and an alarm for one would only fire again and again
        val end = ends(automation).map { it.second }.filter { it > now }.minOrNull()
        val at = listOfNotNull(nextAlarm(automation.triggers, now), end).minOrNull()
        if (!automation.enabled || at == null) {
            cancel(automation)
            return
        }
        // Alarms are set again often, and only a new time is news
        if (at != timeSet(automation.id)) {
            val time = SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(Date(at))
            Logs.get()?.add(automation.id, "alarm", "set for $time")
        }
        times.edit { putLong(automation.id, at) }
        val pi = PendingIntent.getBroadcast(
            context, automation.id.hashCode(), intent(automation.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else if (at != end && isNextAlarmExact(automation.triggers, now)) {
            // Opened from where Android shows the next alarm
            val openApp = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, openApp), pi)
        } else {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** When the time triggers that the routine holds settings for end. Read here, for [AlarmReceiver]. */
    fun ends(automation: Automation) =
        heldEnds(automation.triggers, HeldStore(context).held.starts[automation.id].orEmpty(), ::startKey)

    fun cancel(automation: Automation) {
        times.edit { remove(automation.id) }
        // FLAG_NO_CREATE returns null if no matching PendingIntent exists — nothing to cancel
        val pi = PendingIntent.getBroadcast(
            context, automation.id.hashCode(), intent(automation.id),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pi?.let { manager.cancel(it) }
    }

    private fun intent(id: String) = Intent(context, AlarmReceiver::class.java).apply {
        action = AutomationService.ACTION_FIRE_DAILY_TIME
        putExtra(AutomationService.EXTRA_AUTOMATION_ID, id)
    }
}
