package com.gowthamg.automaton.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gowthamg.automaton.model.Skip
import com.gowthamg.automaton.model.SkipJson
import kotlinx.coroutines.flow.first
import org.json.JSONObject

private val Context.skipDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "skips",
    // Starting empty beats crashing every time the file is read
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/** The latest skip of each automation, by its ID. */
class SkipStore(private val context: Context) {

    suspend fun load(): Map<String, Skip> = context.skipDataStore.data.first().asMap().entries.mapNotNull { (key, value) ->
        runCatching { SkipJson.decode(JSONObject(value.toString())) }.getOrNull()?.let { key.name to it }
    }.toMap()

    /** A null [skip] removes it. */
    suspend fun set(automationId: String, skip: Skip?) {
        val key = stringPreferencesKey(automationId)
        context.skipDataStore.edit {
            if (skip == null) it.remove(key) else it[key] = SkipJson.encode(skip).toString()
        }
    }
}
