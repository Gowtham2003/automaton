package com.gowthamg.pulse

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream

/**
 * All automations and what their scripts stored, in one file the user keeps. Unlike a [PulsePackage] it
 * is private: it has devices, tags, network names and settings in it. Secrets are left out, since their
 * key can't leave the phone. Permissions are restored as saved, so only the user's own backups are safe.
 */
class Backup(
    val createdAt: Long,
    val automations: List<Automation>,
    /** What each automation keeps in `storage`, by its ID. */
    val storage: Map<String, Map<String, String>>,
    /** How many automations in the file this version of Pulse can't read. */
    val unreadable: Int = 0
) {
    fun encode(): ByteArray = JSONObject()
        .put(FORMAT_KEY, FORMAT)
        .put("createdAt", createdAt)
        .put("automations", JSONArray(AutomationJson.encode(automations.map { it.withoutSecrets() })))
        .put("storage", JSONObject(storage.mapValues { JSONObject(it.value) }))
        .toString(2).toByteArray()

    companion object {
        private const val FORMAT_KEY = "pulseBackup"
        private const val FORMAT = 1
        private const val MAX_BYTES = 20 * 1024 * 1024

        /** Throws [InvalidPackageException], whose message can be shown. Doesn't close [input]. */
        fun read(input: InputStream): Backup {
            val text = PulsePackage.readLimited(input, MAX_BYTES, "backup").decodeToString()
            try {
                val json = JSONObject(text)
                if (!json.has(FORMAT_KEY)) throw InvalidPackageException(NOT_A_BACKUP)
                if (json.getInt(FORMAT_KEY) != FORMAT) {
                    throw InvalidPackageException("This backup was made by a newer version of Pulse")
                }
                val saved = json.getJSONArray("automations")
                val automations = AutomationJson.decode(saved.toString()).distinctBy { it.id }.map { it.withoutSecrets() }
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
                // See PulsePackage.read
                throw InvalidPackageException(NOT_A_BACKUP)
            }
        }

        private const val NOT_A_BACKUP = "This file isn't a Pulse backup, or it is damaged"
    }
}

private fun Automation.withoutSecrets() = copy(settingValues = settingValues - secretKeys())

private fun Automation.secretKeys() = settings.filter { it.type == SettingType.SECRET }.map { it.key }.toSet()

/** The one that [saved] stands for: a plugin can only be installed once, so it may have another ID. */
fun List<Automation>.replacedBy(saved: Automation): Automation? = firstOrNull { it.id == saved.id }
    ?: firstOrNull { it.plugin != null && it.plugin.id == saved.plugin?.id }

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
    return restored.copy(enabled = enabled && restored.missingSettings().isEmpty())
}
