package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.Outcome
import com.gowthamg.automaton.model.PhoneSetting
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
    private val bootCount: () -> Int
) {
    val held: Held get() = store.held

    /** Call when a run starts because of [trigger], which has an end. */
    fun begin(routine: String, trigger: String) {
        store.held = held.started(routine, trigger, now()).copy(boot = bootCount())
    }

    fun recorder(routine: String) = ChangeRecorder { setting, write -> record(routine, setting, write) }

    private fun record(routine: String, setting: PhoneSetting, write: () -> Unit) {
        // Torch, and Do Not Disturb from Android 15, are only noted when turned on
        val before = phone.read(setting) ?: "off"
        // A stream that silent or vibrate mutes reads 0, which isn't its volume
        val isMuted = before == "0" &&
            (setting == PhoneSetting.VOLUME_RING || setting == PhoneSetting.VOLUME_NOTIFICATION) &&
            phone.read(PhoneSetting.SOUND_MODE) != "normal"
        if (isMuted) return write()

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
        store.held = held.changed(routine, setting, phone.read(setting) ?: "on")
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

    /** Lets go of everything the routine holds. */
    fun release(routine: String): PutBackReport {
        store.held = held.forget(routine)
        val put = mutableListOf<PhoneSetting>()
        val leftAlone = mutableListOf<PhoneSetting>()
        val failed = mutableListOf<PhoneSetting>()
        // In order, and read one at a time, as putting one back can change the next
        for (setting in PhoneSetting.entries) {
            val current = phone.read(setting)
            val release = held.release(routine, setting, current, phone.isDndOn())
            val outcome = release.outcome
            if (outcome is Outcome.Write && outcome.value != current) {
                val took = runCatching {
                    phone.write(setting, outcome.value)
                    phone.read(setting).let { it == null || it == outcome.value }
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
}
