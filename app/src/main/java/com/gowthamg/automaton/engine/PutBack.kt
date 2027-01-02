package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.EVENT_PUT_BACK
import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.Outcome
import com.gowthamg.automaton.model.PhoneSetting
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.phone.ChangeRecorder
import com.gowthamg.automaton.phone.PhoneStates
import com.gowthamg.automaton.store.HeldSaver

/** What letting go of a routine's settings came to. */
data class PutBackReport(
    val put: List<PhoneSetting>,
    val leftAlone: List<PhoneSetting>,
    /** These stay held, to be tried again. */
    val failed: List<PhoneSetting>
)

/** Notes what runs change and puts it back. The rules are in [Held]. Main-thread only. */
internal class PutBack(
    private val store: HeldSaver,
    private val phone: PhoneStates,
    private val now: () -> Long,
    private val bootCount: () -> Int,
    private val pause: () -> Unit = { Thread.sleep(50) }
) {
    val held: Held get() = store.held

    /**
     * Call when a run starts because of [trigger], which has an end. [since] is when a time trigger was due: a
     * run that is late still ends on time.
     */
    fun begin(routine: String, trigger: String, since: Long? = null) {
        store.held = held.started(routine, trigger, since ?: now()).copy(boot = bootCount())
    }

    fun recorder(routine: String) = ChangeRecorder { setting, write -> record(routine, setting, write) }

    private fun record(routine: String, setting: PhoneSetting, write: () -> Unit) {
        // A setting the phone doesn't have can't be put back, which mustn't keep it from being changed
        val before = runCatching { phone.read(setting) }.getOrElse { return write() }
        // A stream that silent or vibrate mutes reads 0, which isn't its volume
        val isMuted = before == "0" &&
            (setting == PhoneSetting.VOLUME_RING || setting == PhoneSetting.VOLUME_NOTIFICATION) &&
            phone.read(PhoneSetting.SOUND_MODE) != "normal"
        // Giving it a volume unmutes it, so what is to be put back is the sound mode
        if (isMuted) return record(routine, PhoneSetting.SOUND_MODE, write)

        val old = held
        val dndOn = phone.isDndOn() && PhoneSetting.DO_NOT_DISTURB !in old.settings
        // Saved first, so that it isn't lost if the process dies with the setting changed
        store.held = old.changing(routine, setting, before, dndOn)
        try {
            write()
        } catch (e: Exception) {
            store.held = old
            throw e
        }
        val after = runCatching { settled(setting) { it != before } ?: "on" }.getOrNull()
        store.held = held.changed(routine, setting, after)
    }

    /** Android 13 and older change Do Not Disturb a moment after being asked to, so it is waited for. */
    private fun settled(setting: PhoneSetting, isDone: (String) -> Boolean): String? {
        var value = phone.read(setting)
        var tries = 0
        while (setting == PhoneSetting.DO_NOT_DISTURB && value != null && !isDone(value) && tries++ < SETTLE_TRIES) {
            pause()
            value = phone.read(setting)
        }
        return value
    }

    /** Returns true if none of the routine's triggers holds any more, so that it is to be released. */
    fun ended(routine: String, trigger: String): Boolean {
        if (trigger !in held.starts[routine].orEmpty()) return false
        store.held = held.ended(routine, trigger)
        return routine !in held.starts
    }

    /** The routines that are over but couldn't put everything back. */
    fun pending(): List<String> =
        held.settings.values.flatMap { record -> record.holders.map { it.routine } }.distinct()
            .filter { held.isPending(it) }

    /** Ends [triggers], and releases the routine if that leaves none holding. Null if one still does. */
    fun endDue(routine: String, triggers: List<String>): PutBackReport? {
        val isOver = triggers.map { ended(routine, it) }.any { it }
        return if (isOver) release(routine) else null
    }

    /** Lets go of everything the routine holds. */
    fun release(routine: String): PutBackReport {
        store.held = held.forget(routine)
        val put = mutableListOf<PhoneSetting>()
        val leftAlone = mutableListOf<PhoneSetting>()
        val failed = mutableListOf<PhoneSetting>()
        // In order, and read one at a time, as putting one back can change the next
        for (setting in order(routine)) {
            if (held.settings[setting]?.holders?.any { it.routine == routine } != true) continue
            val read = runCatching { phone.read(setting) }
            if (read.isFailure) {
                failed += setting
                continue
            }
            val current = read.getOrNull()
            val release = held.release(routine, setting, current, phone.isDndOn())
            val outcome = release.outcome
            if (outcome is Outcome.Write && outcome.value != current) {
                val took = runCatching {
                    phone.write(setting, outcome.value)
                    settled(setting) { it == outcome.value }.let { it == null || it == outcome.value }
                }.getOrDefault(false)
                if (!took) {
                    failed += setting
                    continue
                }
                put += setting
            }
            if (outcome == Outcome.LeftAlone) leftAlone += setting
            store.held = release.held
        }
        return PutBackReport(put, leftAlone, failed)
    }

    /**
     * Silent and vibrate mute the ring and notification streams, which then read 0 and can't be set. So they go
     * first if the sound mode is going back to one of those, and after it otherwise.
     */
    private fun order(routine: String): List<PhoneSetting> {
        val current = runCatching { phone.read(PhoneSetting.SOUND_MODE) }.getOrNull()
        val mode = held.release(routine, PhoneSetting.SOUND_MODE, current, false).outcome
        if (mode !is Outcome.Write || mode.value == "normal") return PhoneSetting.entries
        val muted = listOf(PhoneSetting.VOLUME_RING, PhoneSetting.VOLUME_NOTIFICATION)
        val order = PhoneSetting.entries - muted.toSet()
        val at = order.indexOf(PhoneSetting.SOUND_MODE)
        return order.take(at) + muted + order.drop(at)
    }
}

/** What Activity shows for a report, or null if there is nothing to say. */
fun PutBackReport.record(routine: String, name: String, now: Long): RunRecord? {
    fun List<PhoneSetting>.listed() = joinToString { it.label }
    val lines = listOfNotNull(
        put.takeIf { it.isNotEmpty() }?.let { "Put back: ${it.listed()}" },
        leftAlone.takeIf { it.isNotEmpty() }?.let { "Left alone, changed since: ${it.listed()}" },
        failed.takeIf { it.isNotEmpty() }?.let { "Error: Couldn't put back: ${it.listed()}" }
    )
    if (lines.isEmpty()) return null
    return RunRecord(
        automationId = routine, automationName = name, triggeredAt = now,
        success = failed.isEmpty(), output = lines.joinToString("\n"), event = EVENT_PUT_BACK
    )
}

/** Tries of 50ms that Do Not Disturb is waited for. */
private const val SETTLE_TRIES = 20
