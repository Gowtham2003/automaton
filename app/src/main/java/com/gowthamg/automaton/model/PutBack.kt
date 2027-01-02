package com.gowthamg.automaton.model

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// Which routines hold which settings, and what each is to go back to. The values are as PhoneStates reads them.

/** What can be put back, in the order it is. */
enum class PhoneSetting(val label: String) {
    DO_NOT_DISTURB("Do Not Disturb"),
    SOUND_MODE("sound mode"),
    VOLUME_MEDIA("media volume"),
    VOLUME_RING("ring volume"),
    VOLUME_NOTIFICATION("notification volume"),
    VOLUME_ALARM("alarm volume"),
    BRIGHTNESS("brightness"),
    SCREEN_TIMEOUT("screen timeout"),
    TORCH("torch")
}

/** A routine that changed a setting. [set] is what it read back as, or null if that isn't known. */
data class Holder(val routine: String, val set: String?)

/** A setting's value before any routine changed it, and who has since, newest last. */
data class SettingRecord(val original: String, val holders: List<Holder>, val dndWasOn: Boolean = false)

sealed interface Outcome {
    /** This is what the setting is to be now. */
    data class Write(val value: String) : Outcome

    /** Someone else changed it, or changing it would undo more than the routine did. */
    object LeftAlone : Outcome

    object Unchanged : Outcome
}

data class Release(val held: Held, val outcome: Outcome)

data class Held(
    /** The triggers of each routine that haven't ended and when each last fired, by the routine's ID. */
    val starts: Map<String, Map<String, Long>> = emptyMap(),
    val settings: Map<PhoneSetting, SettingRecord> = emptyMap(),
    /** The phone's start count when this was saved, to tell a restart. */
    val boot: Int = 0
) {
    fun started(routine: String, trigger: String, now: Long) =
        copy(starts = starts + (routine to starts[routine].orEmpty() + (trigger to now)))

    fun ended(routine: String, trigger: String): Held {
        val left = starts[routine].orEmpty() - trigger
        return if (left.isEmpty()) forget(routine) else copy(starts = starts + (routine to left))
    }

    /** Drops the routine's starts. What it changed stays held until it is released. */
    fun forget(routine: String) = copy(starts = starts - routine)

    /** Whether the routine is over but still has something to put back. */
    fun isPending(routine: String) =
        routine !in starts && settings.values.any { record -> record.holders.any { it.routine == routine } }

    /** Call before [routine] changes a setting that is [before] now, or null if that can't be read. */
    fun changing(routine: String, setting: PhoneSetting, before: String?, dndOn: Boolean): Held {
        val old = settings[setting]
        val newest = old?.holders?.lastOrNull()?.set
        // If it isn't what the newest holder set, someone else changed it, and that is what to go back to
        val record = if (old == null || newest != null && before != null && newest != before) {
            // Torch, and Do Not Disturb from Android 15, can't be read and are only noted when turned on
            SettingRecord(before ?: "off", listOf(Holder(routine, null)), dndOn)
        } else {
            old.copy(holders = old.holders.filterNot { it.routine == routine } + Holder(routine, null))
        }
        return copy(settings = settings + (setting to record))
    }

    /** Call after the change, with what the setting reads as now. */
    fun changed(routine: String, setting: PhoneSetting, after: String?): Held {
        val record = settings[setting] ?: return this
        val holders = record.holders.map { if (it.routine == routine) it.copy(set = after) else it }
        return copy(settings = settings + (setting to record.copy(holders = holders)))
    }

    /** What to do with a setting when [routine] lets go of it. [current] is null if it can't be read. */
    fun release(routine: String, setting: PhoneSetting, current: String?, dndOn: Boolean): Release {
        val record = settings[setting]
        val holder = record?.holders?.firstOrNull { it.routine == routine }
            ?: return Release(this, Outcome.Unchanged)
        val others = record.holders - holder
        val dropped = copy(settings = settings - setting)
        fun kept() = copy(settings = settings + (setting to record.copy(holders = others)))
        if (record.holders.last() != holder) return Release(kept(), Outcome.Unchanged)
        // Already what it would be put back to, so there is nothing to do or to report
        if (current == (others.lastOrNull()?.set ?: record.original)) {
            return Release(if (others.isEmpty()) dropped else kept(), Outcome.Unchanged)
        }

        val changedByOthers = current != null && holder.set != null && current != holder.set
        // Changing the ringer mode would turn off a Do Not Disturb that isn't the routine's
        val unsafe = setting == PhoneSetting.SOUND_MODE &&
            (record.dndWasOn || holder.set == "vibrate" && dndOn)
        if (changedByOthers || unsafe) return Release(dropped, Outcome.LeftAlone)
        if (others.isEmpty()) return Release(dropped, Outcome.Write(record.original))
        return Release(kept(), Outcome.Write(others.last().set ?: record.original))
    }
}

object HeldJson {

    fun encode(held: Held): String = JSONObject()
        .put("starts", JSONObject(held.starts.mapValues { JSONObject(it.value) }))
        .put("boot", held.boot)
        .put("settings", JSONObject(held.settings.entries.associate { (setting, record) ->
            setting.name to JSONObject()
                .put("original", record.original)
                .put("dndWasOn", record.dndWasOn)
                .put("holders", JSONArray(record.holders.map {
                    JSONObject().put("routine", it.routine).putOpt("set", it.set)
                }))
        }))
        .toString()

    /** Nothing is held if [json] is missing or can't be read. */
    fun decode(json: String?): Held {
        if (json == null) return Held()
        return try {
            val saved = JSONObject(json)
            val starts = saved.getJSONObject("starts")
            val settings = saved.getJSONObject("settings")
            Held(
                starts = starts.keys().asSequence().associateWith { id ->
                    val triggers = starts.getJSONObject(id)
                    triggers.keys().asSequence().associateWith { triggers.getLong(it) }
                },
                settings = settings.keys().asSequence().associate { name ->
                    val record = settings.getJSONObject(name)
                    val holders = record.getJSONArray("holders")
                    PhoneSetting.valueOf(name) to SettingRecord(
                        record.getString("original"),
                        List(holders.length()) {
                            val holder = holders.getJSONObject(it)
                            Holder(holder.getString("routine"), if (holder.has("set")) holder.getString("set") else null)
                        },
                        record.getBoolean("dndWasOn")
                    )
                },
                boot = saved.getInt("boot")
            )
        } catch (_: JSONException) {
            Held()
        } catch (_: IllegalArgumentException) {
            Held()
        }
    }
}
