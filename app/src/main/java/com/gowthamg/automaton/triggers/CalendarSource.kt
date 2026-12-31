package com.gowthamg.automaton.triggers

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.provider.CalendarContract
import androidx.core.content.edit
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.AutomationJson
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.calendarData
import com.gowthamg.automaton.canReadCalendar
import com.gowthamg.automaton.dueEvents
import com.gowthamg.automaton.launchAwake
import com.gowthamg.automaton.nextMoment
import com.gowthamg.automaton.readOccurrences
import com.gowthamg.automaton.setCalendarAlarm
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
        val events = withContext(Dispatchers.IO) { context.readOccurrences(now - DAY_MS, now + AHEAD_MS) }
        // Read again, since they may have changed meanwhile
        val routines = active()
        routines.forEach { automation ->
            val triggers = automation.calendarTriggers
            val encoded = AutomationJson.encodeTriggers(automation.triggers)
            val saved = state.getString(automation.id, null)?.let(::JSONObject)
                ?.takeIf { it.getString("triggers") == encoded }
            // Also if the clock was set back
            val since = minOf(saved?.getLong("since") ?: now, now)
            val handled = saved?.getJSONArray("handled")
                ?.let { array -> List(array.length()) { array.getString(it) } }.orEmpty().toSet()
            val due = triggers.flatMap { trigger ->
                dueEvents(trigger, events, since, handled, now).map { trigger to it }
            }.distinctBy { it.second.key }.sortedBy { it.second.moment }
            // Saved before running, so that a crash can't run a moment again. A key ends in its time.
            val kept = (handled + due.map { it.second.key }).filter { it.substringAfter(':').toLong() > now - DAY_MS }
            state.edit {
                putString(
                    automation.id,
                    JSONObject().put("triggers", encoded).put("since", since).put("handled", JSONArray(kept)).toString()
                )
            }
            due.forEach { (trigger, found) ->
                val data = calendarData(found.occurrence, automation.permissions)
                host.fire(automation, trigger.displayName, data, found.moment)
            }
        }
        val next = nextMoment(routines.flatMap { it.calendarTriggers }, events, now)
        context.setCalendarAlarm(if (routines.isEmpty()) null else minOf(next ?: Long.MAX_VALUE, now + DAY_MS))
    }

    private fun active(): List<Automation> {
        host.automations.filter { !it.enabled && it.calendarTriggers.isNotEmpty() }.forEach(::forget)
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
