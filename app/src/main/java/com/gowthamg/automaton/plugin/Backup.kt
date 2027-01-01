package com.gowthamg.automaton.plugin

import com.gowthamg.automaton.model.missingSetup
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.store.AutomationJson
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream

/**
 * All automations and what their scripts stored, in one file the user keeps. Unlike an [AutomatonPackage] it
 * is private: it has devices, tags, network names and settings in it. Secrets are left out, since their
 * key can't leave the phone. Permissions are restored as saved, so only the user's own backups are safe.
 */
class Backup(
    val createdAt: Long,
    val automations: List<Automation>,
    /** What each automation keeps in `storage`, by its ID. */
    val storage: Map<String, Map<String, String>>,
    /** How many automations in the file this version of Automaton can't read. */
    val unreadable: Int = 0
) {
    /** Throws [InvalidPackageException] rather than make a file that [read] would refuse. */
    fun encode(): ByteArray = JSONObject()
        .put(FORMAT_KEY, FORMAT)
        .put("createdAt", createdAt)
        .put("automations", JSONArray(AutomationJson.encode(automations.map { it.withoutSecrets() })))
        .put("storage", JSONObject(storage.mapValues { JSONObject(it.value) }))
        .toString(2).toByteArray()
        .also {
            if (it.size > MAX_BYTES) {
                throw InvalidPackageException(
                    "The backup would be over ${MAX_BYTES / (1024 * 1024)} MB, too large to restore. " +
                        "Delete routines that keep a lot in storage, or their storage."
                )
            }
        }

    companion object {
        private const val FORMAT_KEY = "automatonBackup"
        private const val FORMAT = 1

        // The app was called Pulse before, with another application ID, so a backup is the only way to
        // bring automations over from it
        private const val OLD_FORMAT_KEY = "pulseBackup"
        private const val OLD_PLUGIN_PREFIX = "com.gowthamg.pulse."
        private const val PLUGIN_PREFIX = "com.gowthamg.automaton."
        private const val MAX_BYTES = 20 * 1024 * 1024

        /** Throws [InvalidPackageException], whose message can be shown. Doesn't close [input]. */
        fun read(input: InputStream): Backup {
            val text = AutomatonPackage.readLimited(input, MAX_BYTES, "backup").decodeToString()
            try {
                val json = JSONObject(text)
                val formatKey = listOf(FORMAT_KEY, OLD_FORMAT_KEY).firstOrNull { json.has(it) }
                    ?: throw InvalidPackageException(NOT_A_BACKUP)
                if (json.getInt(formatKey) != FORMAT) {
                    throw InvalidPackageException("This backup was made by a newer version of Automaton")
                }
                val saved = json.getJSONArray("automations")
                val automations = AutomationJson.decode(saved.toString()).distinctBy { it.id }
                    .map { it.withoutSecrets().withRenamedPlugin() }
                val storage = json.getJSONObject("storage")
                return Backup(
                    json.getLong("createdAt"),
                    automations,
                    storage.keys().asSequence().associateWith { id ->
                        val values = storage.getJSONObject(id)
                        values.keys().asSequence().associateWith { values.getString(it) }
                    },
                    unreadable = saved.length() - automations.size
                )
            } catch (_: JSONException) {
                throw InvalidPackageException(NOT_A_BACKUP)
            } catch (_: StackOverflowError) {
                // See AutomatonPackage.read
                throw InvalidPackageException(NOT_A_BACKUP)
            }
        }

        /** Official plugins got new IDs with the app's new name. Without them, they couldn't be updated. */
        private fun Automation.withRenamedPlugin(): Automation {
            if (plugin == null || !plugin.id.startsWith(OLD_PLUGIN_PREFIX)) return this
            return copy(
                plugin = plugin.copy(
                    id = PLUGIN_PREFIX + plugin.id.removePrefix(OLD_PLUGIN_PREFIX),
                    author = if (plugin.author == "Pulse") "Automaton" else plugin.author
                )
            )
        }

        private const val NOT_A_BACKUP = "This file isn't an Automaton backup, or it is damaged"
    }
}

private fun Automation.withoutSecrets() = copy(settingValues = settingValues - secretKeys())

private fun Automation.secretKeys() = settings.filter { it.type == SettingType.SECRET }.map { it.key }.toSet()

/** The one that [saved] stands for: a plugin can only be installed once, so it may have another ID. */
fun List<Automation>.replacedBy(saved: Automation): Automation? = firstOrNull { it.id == saved.id }
    ?: firstOrNull { it.plugin != null && it.plugin.id == saved.plugin?.id }

/**
 * What restoring puts on a phone with the [current] routines: each routine of the backup as it will be, with its
 * script storage. "Run a routine" follows a routine that keeps the ID it has on the phone.
 */
fun Backup.restoredInto(current: List<Automation>): List<Pair<Automation, Map<String, String>>> {
    // Each one takes its place before the next is looked at, as two can stand for the same one
    val after = current.toMutableList()
    val restored = automations.map { saved ->
        val old = after.replacedBy(saved)
        val routine = saved.restoredOver(old)
        if (old == null) after.add(routine) else after[after.indexOf(old)] = routine
        saved to routine
    }
    val newIds = restored.associate { (saved, routine) -> saved.id to routine.id }
    return restored.map { (saved, routine) -> routine.following(newIds) to storage[saved.id].orEmpty() }
}

private fun Automation.following(newIds: Map<String, String>): Automation {
    val before = actions ?: return this
    val after = before.map {
        if (it is Action.RunRoutine) Action.RunRoutine(newIds[it.routine] ?: it.routine) else it
    }
    return if (after == before) this else copy(actions = after, script = after.toScript())
}

/**
 * This automation from a backup, taking the place of [current] if there is one. It keeps what only this
 * phone has: the ID that widgets use, the tile and the secrets. It is off if something has to be filled in.
 */
fun Automation.restoredOver(current: Automation?): Automation {
    val keptSecrets = current?.settingValues.orEmpty().filterKeys { it in secretKeys() && it in current!!.secretKeys() }
    val restored = copy(
        id = current?.id ?: id,
        tileSlot = current?.tileSlot,
        settingValues = settingValues + keptSecrets
    )
    return restored.copy(enabled = enabled && restored.missingSetup().isEmpty())
}
