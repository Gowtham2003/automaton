package com.gowthamg.automaton.triggers

import android.os.PowerManager
import com.gowthamg.automaton.Alarms
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.Logs
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.dueTrigger
import com.gowthamg.automaton.lastOccurrence
import com.gowthamg.automaton.launchAwake
import com.gowthamg.automaton.overdueTrigger
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Daily time, repeat, and sunrise and sunset triggers. */
internal class AlarmSource(
    private val host: TriggerHost,
    private val find: suspend (id: String) -> Automation?
) : TriggerSource {
    /** The time each automation's alarm is set for, by ID. Saved, since the alarm outlives the process. */
    private val alarms = Alarms(host.context)

    /** Sets every alarm again, and first runs what is overdue. */
    override fun sync() {
        host.automations.forEach { automation ->
            val overdue = alarms.timeSet(automation.id)?.takeIf { automation.enabled }
                ?.let { overdueTrigger(automation.triggers, it, System.currentTimeMillis()) }
            // First, so that the overdue alarm is ignored if it arrives after all
            alarms.schedule(automation)
            if (overdue != null) fireTimed(automation, overdue)
        }
    }

    /** Alarms stay set while Automaton isn't running. */
    override fun close() {}

    fun cancel(automation: Automation) = alarms.cancel(automation)

    fun fire(id: String) {
        host.launchAwake(LOAD_WAKE_MS) {
            val automation = find(id)
            if (automation == null || !automation.enabled) return@launchAwake
            val now = System.currentTimeMillis()
            // MIUI can deliver an alarm minutes early. It is also "early" if syncAlarms already ran it as overdue.
            val due = alarms.timeSet(id) ?: now
            val isEarly = due > now
            val time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(due))
            val screen = if (host.context.getSystemService(PowerManager::class.java).isInteractive) "on" else "off"
            Logs.get()?.add(
                id, "alarm",
                "\"${automation.name}\" " + if (isEarly) "early, set again" else "due $time, screen $screen"
            )
            alarms.schedule(automation)
            if (!isEarly) dueTrigger(automation.triggers, now)?.let { fireTimed(automation, it) }
        }
    }

    private fun fireTimed(automation: Automation, trigger: Trigger) {
        val data = JSONObject()
        when (trigger) {
            is Trigger.DailyTime -> data.put("hour", trigger.hour).put("minute", trigger.minute)
            is Trigger.Interval -> data.put("minutes", trigger.minutes)
            else -> {}
        }
        val scheduledAt = lastOccurrence(trigger, System.currentTimeMillis())
        if (trigger is Trigger.Sun && scheduledAt != null) {
            // The time of the sunrise or sunset itself, without the offset. The location stays private.
            val sun = Calendar.getInstance().apply { timeInMillis = scheduledAt - trigger.offset * 60_000L }
            data.put("event", trigger.event.name.lowercase(Locale.ROOT)).put("offset", trigger.offset)
                .put("hour", sun.get(Calendar.HOUR_OF_DAY)).put("minute", sun.get(Calendar.MINUTE))
        }
        host.fire(automation, trigger.displayName, data, scheduledAt)
    }
}
