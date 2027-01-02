package com.gowthamg.automaton.triggers

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.edit
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.CalendarProgress
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.after
import com.gowthamg.automaton.model.at
import com.gowthamg.automaton.model.calendarData
import com.gowthamg.automaton.model.dueEvents
import com.gowthamg.automaton.model.isOn
import com.gowthamg.automaton.model.nextEnd
import com.gowthamg.automaton.model.nextMoment
import com.gowthamg.automaton.phone.canReadCalendar
import com.gowthamg.automaton.phone.readOccurrences
import com.gowthamg.automaton.phone.setCalendarAlarm
import com.gowthamg.automaton.store.AutomationJson
import com.gowthamg.automaton.store.HeldStore
import com.gowthamg.automaton.store.startKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Calendar triggers. There is one alarm for all of them, set for the next moment in the events read from the
 * calendar, which are read again when the calendar changes.
 */
internal class CalendarSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    /** Per routine: its triggers, since when they count and the moments already run. */
    private val state = context.getSharedPreferences("calendar", Context.MODE_PRIVATE)

    // One reading at a time, or two could run the same moment
    private val reading = Mutex()
    private var isObserving = false
    private var settleJob: Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        // The calendar reports one change many times
        override fun onChange(selfChange: Boolean) {
            settleJob?.cancel()
            settleJob = host.launchAwake(SETTLE_MS + LOAD_WAKE_MS) {
                delay(SETTLE_MS)
                sync()
            }
        }
    }

    override fun sync() {
        // Nothing to do for most users, who have no calendar trigger
        if (!isObserving && state.all.isEmpty() && host.automations.none { it.calendarTriggers.isNotEmpty() }) return
        host.launchAwake(LOAD_WAKE_MS) { reading.withLock { read() } }
    }

    fun forget(automation: Automation) = state.edit { remove(automation.id) }

    private suspend fun read() {
        if (active().isEmpty() || !context.canReadCalendar()) {
            stop()
            return
        }
        observe()
        val now = System.currentTimeMillis()
        val found = withContext(Dispatchers.IO) { context.readOccurrences(now - DAY_MS, now + AHEAD_MS) }
        val events = found.orEmpty()
        // Read again, since they may have changed meanwhile
        val routines = active()
        routines.forEach { automation ->
            val triggers = automation.calendarTriggers
            val encoded = AutomationJson.encodeTriggers(automation.triggers)
            val saved = state.getString(automation.id, null)?.let(::JSONObject)
                ?.takeIf { it.getString("triggers") == encoded }
            val progress = saved?.let {
                val handled = it.getJSONArray("handled")
                CalendarProgress(it.getLong("since"), List(handled.length()) { i -> handled.getString(i) }.toSet())
            }.at(now)
            val due = triggers.flatMap { trigger ->
                dueEvents(trigger, events, progress.since, progress.handled, now).map { trigger to it }
            }.distinctBy { it.second.key }.sortedBy { it.second.moment }
            // Saved before running, so that a crash can't run a moment again
            val after = progress.after(due.map { it.second.key }, now)
            state.edit {
                putString(
                    automation.id,
                    JSONObject().put("triggers", encoded).put("since", after.since)
                        .put("handled", JSONArray(after.handled)).toString()
                )
            }
            due.forEach { (trigger, found) ->
                val data = calendarData(trigger, found.occurrence, automation.permissions)
                host.fire(automation, trigger, data, found.moment)
            }
        }
        val starts = HeldStore(context).held.starts
        val held = routines.flatMap { automation ->
            val keys = starts[automation.id].orEmpty().keys
            automation.calendarTriggers.filter { startKey(it) in keys }.map { automation to it }
        }
        // A calendar that couldn't be read ends nothing
        if (found != null) held.filterNot { (_, trigger) -> trigger.isOn(events, now) }.forEach { (automation, over) ->
            host.end { a, t -> a.id == automation.id && t == over }
        }
        val next = listOfNotNull(
            nextMoment(routines.flatMap { it.calendarTriggers }, events, now),
            held.mapNotNull { (_, trigger) -> nextEnd(trigger, events, now) }.minOrNull()
        ).minOrNull()
        context.setCalendarAlarm(if (routines.isEmpty()) null else minOf(next ?: Long.MAX_VALUE, now + DAY_MS))
    }

    private fun active(): List<Automation> {
        // Also one whose calendar trigger was removed, or adding it back would take up where it left off
        host.automations.filter { !it.enabled || it.calendarTriggers.isEmpty() }.forEach(::forget)
        return host.automations.filter { it.enabled && it.calendarTriggers.isNotEmpty() }
    }

    private val Automation.calendarTriggers get() = triggers.filterIsInstance<Trigger.CalendarEvent>()

    private fun observe() {
        if (isObserving) return
        try {
            context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
            isObserving = true
        } catch (e: SecurityException) {
            // Android throws this if it has no calendar storage, as on a phone where that was removed
            Log.w("Automaton", "Couldn't watch the calendar", e)
        }
    }

    private fun stop() {
        close()
        context.setCalendarAlarm(null)
    }

    /** The alarm stays set while Automaton isn't running. */
    override fun close() {
        settleJob?.cancel()
        if (isObserving) context.contentResolver.unregisterContentObserver(observer)
        isObserving = false
    }

    private companion object {
        const val SETTLE_MS = 2_000L
        const val DAY_MS = 24 * 60 * 60_000L
        const val AHEAD_MS = 30 * DAY_MS
    }
}
