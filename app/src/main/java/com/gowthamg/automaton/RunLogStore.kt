package com.gowthamg.automaton

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.runLogDataStore: DataStore<Preferences> by preferencesDataStore(name = "run_log")

private val KEY_RECORDS = stringPreferencesKey("records")

class RunLogStore(private val context: Context) {

    companion object {
        /** About three days of an automation that repeats every 15 minutes. */
        const val CAPACITY = 300
    }

    suspend fun load(): List<RunRecord> {
        val json = context.runLogDataStore.data.first()[KEY_RECORDS] ?: return emptyList()
        return try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { array.optJSONObject(it)?.toRunRecord() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun append(record: RunRecord, capacity: Int = CAPACITY) {
        context.runLogDataStore.edit { prefs ->
            val existing = try {
                val raw = prefs[KEY_RECORDS]
                if (raw != null) JSONArray(raw) else JSONArray()
            } catch (e: Exception) {
                JSONArray()
            }

            // Prepend newest, then prune oldest beyond capacity
            val updated = JSONArray()
            updated.put(record.toJson())
            val keepCount = minOf(existing.length(), capacity - 1)
            for (i in 0 until keepCount) updated.put(existing.getJSONObject(i))

            prefs[KEY_RECORDS] = updated.toString()
        }
    }

    // — Serialization —

    private fun RunRecord.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("automationId", automationId)
        .put("automationName", automationName)
        .put("triggeredAt", triggeredAt)
        .put("success", success)
        .put("output", output)

    private fun JSONObject.toRunRecord(): RunRecord? = runCatching {
        RunRecord(
            id             = getString("id"),
            automationId   = getString("automationId"),
            automationName = getString("automationName"),
            triggeredAt    = getLong("triggeredAt"),
            success        = getBoolean("success"),
            output         = optString("output", "")
        )
    }.getOrNull()
}
