package com.gowthamg.automaton.model

import org.json.JSONObject

/** A time a trigger fired and the automation wasn't run. It isn't a run: nothing was carried out. */
data class Skip(val at: Long, val event: String, val reason: SkipReason)

sealed class SkipReason {
    /** [condition] is the one that wasn't met. */
    data class NotMet(val condition: Condition) : SkipReason()

    /** The last run of a routine on a frequent trigger was still going. */
    data object StillRunning : SkipReason()

    /** Too many runs of the routine were already waiting for their turn. */
    data object QueueFull : SkipReason()

    /** Android didn't let Automaton start for an alarm. */
    data object NotStarted : SkipReason()
}

/** [skip] if it is newer than the latest run, so that it still says something. */
fun skipToShow(skip: Skip?, latest: RunRecord?): Skip? = skip?.takeIf { latest == null || it.at > latest.triggeredAt }

/**
 * The condition to name for why this one isn't met, or null if it is: in an "all" group the first that fails,
 * and an "any" group as a whole.
 */
fun Condition.unmet(now: Situation): Condition? = when {
    isMet(now) -> null
    this is Condition.Group && !any -> conditions.firstNotNullOf { it.unmet(now) }
    else -> this
}

object SkipJson {
    fun encode(skip: Skip): JSONObject = JSONObject()
        .put("at", skip.at)
        .put("event", skip.event)
        .apply {
            when (val reason = skip.reason) {
                // Conditions are only encoded as groups, so one is put in a group of its own
                is SkipReason.NotMet -> put(
                    "condition",
                    ConditionJson.encode(
                        reason.condition as? Condition.Group ?: Condition.Group(conditions = listOf(reason.condition))
                    )
                )
                SkipReason.StillRunning -> put("reason", "running")
                SkipReason.QueueFull -> put("reason", "queueFull")
                SkipReason.NotStarted -> put("reason", "notStarted")
            }
        }

    /** Null if it can't be read. */
    fun decode(json: JSONObject): Skip? = runCatching {
        val reason = when (json.optString("reason")) {
            "running" -> SkipReason.StillRunning
            "queueFull" -> SkipReason.QueueFull
            "notStarted" -> SkipReason.NotStarted
            else -> {
                val group = ConditionJson.decode(json.getJSONObject("condition"))
                SkipReason.NotMet(group.conditions.singleOrNull()?.takeUnless { group.any } ?: group)
            }
        }
        Skip(json.getLong("at"), json.getString("event"), reason)
    }.getOrNull()
}
