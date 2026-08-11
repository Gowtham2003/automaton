package com.gowthamg.pulse

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONObject

private val Context.storageDataStore: DataStore<Preferences> by preferencesDataStore(name = "storage")
private val KEY_DATA = stringPreferencesKey("data")

class StorageStore(private val context: Context) {

    suspend fun get(key: String): String? {
        val raw = context.storageDataStore.data.first()[KEY_DATA] ?: return null
        return try {
            val obj = JSONObject(raw)
            if (obj.has(key)) obj.getString(key) else null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun set(key: String, value: String) {
        context.storageDataStore.edit { prefs ->
            val obj = try {
                val raw = prefs[KEY_DATA]
                if (raw != null) JSONObject(raw) else JSONObject()
            } catch (e: Exception) {
                JSONObject()
            }
            obj.put(key, value)
            prefs[KEY_DATA] = obj.toString()
        }
    }
}
