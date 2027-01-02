package com.gowthamg.automaton.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** The output of a script that logged nothing. */
internal const val NO_OUTPUT = "(no output)"

data class RunRecord(
    val id: String = UUID.randomUUID().toString(),
    val automationId: String,
    val automationName: String,  // denormalized — survives automation deletion
    /** When its trigger fired. In records without a [durationMs], which are older, it is when the run ended. */
    val triggeredAt: Long,
    val success: Boolean,
    val output: String,          // joined output lines; error lines prefixed "Error: "
    /** How long the script took, including sleeping and waiting for answers. */
    val durationMs: Long? = null,
    /** What started it, as in `atm.context.trigger.label`. */
    val event: String? = null,
    /** For a daily or repeat trigger, the time it was set for. */
    val scheduledAt: Long? = null
) {
    val finishedAt: Long get() = triggeredAt + (durationMs ?: 0)

    /** How long after its time it started, or null if it had none. */
    val lateMs: Long? get() = scheduledAt?.let { (triggeredAt - it).coerceAtLeast(0) }

    /** Succeeded with nothing to say, so lists give it one quiet line. */
    val isSilent: Boolean get() = success && output.trim().let { it.isEmpty() || it == NO_OUTPUT }

    /** The one line that says most about the run: its first error if it failed, else its first line. */
    val summaryLine: String get() {
        val lines = output.trim().lineSequence()
        return lines.firstOrNull { !success && it.startsWith("Error: ") } ?: lines.first()
    }
}

/** The latest run of a routine. Putting back isn't one, and mustn't hide a run that failed. */
fun List<RunRecord>.lastRun(automationId: String): RunRecord? =
    firstOrNull { it.automationId == automationId && it.event != EVENT_PUT_BACK }

/** What a number of runs have in common. */
class RunStats(records: List<RunRecord>) {
    private val runs = records.filter { it.event != EVENT_PUT_BACK }

    val count = runs.size
    val failed = runs.count { !it.success }

    /** The median, since a single slow run would distort an average. Null if none has a duration. */
    val usualDurationMs: Long? = runs.mapNotNull { it.durationMs }.median()

    /** The median of the runs with a set time, or null if there are none. */
    val usualLateMs: Long? = runs.mapNotNull { it.lateMs }.median()

    private fun List<Long>.median(): Long? = if (isEmpty()) null else sorted().let { (it[(size - 1) / 2] + it[size / 2]) / 2 }
}

/**
 * Puts runs next to each other together if they say the same: one automation, with the same output.
 * Failed runs always stay alone, so that none is overlooked.
 */
fun List<RunRecord>.foldRepeats(): List<List<RunRecord>> = fold(mutableListOf<MutableList<RunRecord>>()) { groups, run ->
    val previous = groups.lastOrNull()?.last()
    val isRepeat = previous != null && previous.success && run.success &&
        previous.automationId == run.automationId && previous.output.trim() == run.output.trim()
    if (isRepeat) groups.last().add(run) else groups.add(mutableListOf(run))
    groups
}

/** For example "40 ms", "1.2 s", "42 s" or "3 min 5 s". */
fun durationText(ms: Long): String {
    val seconds = ms / 1_000
    return when {
        ms < 1_000 -> "$ms ms"
        seconds < 10 -> "%.1f s".format(ms / 100 / 10.0)
        seconds < 60 -> "$seconds s"
        seconds % 60 == 0L -> "${seconds / 60} min"
        else -> "${seconds / 60} min ${seconds % 60} s"
    }
}

object RunRecordJson {

    fun encode(record: RunRecord): JSONObject = JSONObject()
        .put("id", record.id)
        .put("automationId", record.automationId)
        .put("automationName", record.automationName)
        .put("triggeredAt", record.triggeredAt)
        .put("success", record.success)
        .put("output", record.output)
        .putOpt("durationMs", record.durationMs)
        .putOpt("event", record.event)
        .putOpt("scheduledAt", record.scheduledAt)

    /** Entries that can't be read are skipped. */
    fun decode(array: JSONArray): List<RunRecord> =
        (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::decodeOne) }

    private fun decodeOne(json: JSONObject): RunRecord? = runCatching {
        RunRecord(
            id             = json.getString("id"),
            automationId   = json.getString("automationId"),
            automationName = json.getString("automationName"),
            triggeredAt    = json.getLong("triggeredAt"),
            success        = json.getBoolean("success"),
            output         = json.optString("output", ""),
            durationMs     = if (json.has("durationMs")) json.getLong("durationMs") else null,
            event          = if (json.has("event")) json.getString("event") else null,
            scheduledAt    = if (json.has("scheduledAt")) json.getLong("scheduledAt") else null
        )
    }.getOrNull()
}
