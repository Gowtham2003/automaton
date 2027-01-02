package com.gowthamg.automaton.triggers

import android.os.PowerManager
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.lastOccurrence
import com.gowthamg.automaton.model.overdueTrigger
import com.gowthamg.automaton.model.startDue
import org.json.JSONObject
import java.text.SimpleDateFormat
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
    override fun sync() = host.automations.forEach(::sync)

    fun sync(automation: Automation) {
        endDue(automation)
        val overdue = alarms.timeSet(automation.id)?.takeIf { automation.enabled }
            ?.let { overdueTrigger(automation.triggers, it, System.currentTimeMillis()) }
        // First, so that the overdue alarm is ignored if it arrives after all
        alarms.schedule(automation)
        if (overdue != null) fireTimed(automation, overdue)
    }

    /** Ends the time windows that are over, however late. */
    private fun endDue(automation: Automation) {
        val now = System.currentTimeMillis()
        alarms.ends(automation).filter { it.second <= now }.forEach { (trigger) ->
            host.end { a, t -> a.id == automation.id && t == trigger }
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
            endDue(automation)
            alarms.schedule(automation)
            // The alarm may have been for an end only
            if (!isEarly) startDue(automation.triggers, due, now)?.let { fireTimed(automation, it) }
        }
    }

    private fun fireTimed(automation: Automation, trigger: Trigger) {
        val data = JSONObject()
        when (trigger) {
            is Trigger.DailyTime -> data.put("hour", trigger.hour).put("minute", trigger.minute)
            is Trigger.Interval -> data.put("intervalMinutes", trigger.minutes)
            else -> {}
        }
        val scheduledAt = lastOccurrence(trigger, System.currentTimeMillis())
        if (trigger is Trigger.Sun) {
            data.put("sunEvent", trigger.event.name.lowercase(Locale.ROOT)).put("offsetMinutes", trigger.offset)
            // The time of the sunrise or sunset itself, without the offset. The location stays private.
            if (scheduledAt != null) data.put("sunTime", scheduledAt - trigger.offset * 60_000L)
        }
        host.fire(automation, trigger, data, scheduledAt)
    }
}
