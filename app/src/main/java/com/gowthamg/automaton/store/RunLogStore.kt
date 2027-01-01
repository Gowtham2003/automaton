package com.gowthamg.automaton.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.RunRecordJson
import kotlinx.coroutines.flow.first
import org.json.JSONArray

private val Context.runLogDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "run_log",
    // Starting empty beats crashing every time the file is read
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

private val KEY_RECORDS = stringPreferencesKey("records")

class RunLogStore(private val context: Context) {

    companion object {
        /** About three days of an automation that repeats every 15 minutes. */
        const val CAPACITY = 300
    }

    suspend fun load(): List<RunRecord> {
        val json = context.runLogDataStore.data.first()[KEY_RECORDS] ?: return emptyList()
        return try {
            RunRecordJson.decode(JSONArray(json))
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
            updated.put(RunRecordJson.encode(record))
            val keepCount = minOf(existing.length(), capacity - 1)
            for (i in 0 until keepCount) updated.put(existing.get(i))

            prefs[KEY_RECORDS] = updated.toString()
        }
    }
}
