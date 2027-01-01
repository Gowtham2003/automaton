package com.gowthamg.automaton.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gowthamg.automaton.script.ScriptStorage
import kotlinx.coroutines.flow.first
import org.json.JSONObject

internal val Context.storageDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "storage",
    // Starting empty beats crashing every time the file is read
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/** Backs the script `storage` API. Each [owner] (an automation ID, or [EDITOR]) only sees its own data. */
class StorageStore(private val context: Context, owner: String) : ScriptStorage {

    private val dataKey = keyFor(owner)

    override suspend fun get(key: String): String? {
        val obj = context.storageDataStore.data.first()[dataKey].toJsonObject()
        return if (obj.has(key)) obj.getString(key) else null
    }

    override suspend fun set(key: String, value: String) {
        context.storageDataStore.edit { prefs ->
            prefs[dataKey] = storedWith(prefs[dataKey], key, value)
        }
    }

    override suspend fun delete(key: String) {
        context.storageDataStore.edit { prefs ->
            val values = prefs[dataKey].toJsonObject()
            values.remove(key)
            prefs[dataKey] = values.toString()
        }
    }

    override suspend fun keys(): List<String> = getAll().keys.sorted()

    suspend fun getAll(): Map<String, String> {
        val obj = context.storageDataStore.data.first()[dataKey].toJsonObject()
        return obj.keys().asSequence().associateWith { obj.getString(it) }
    }

    suspend fun replaceAll(values: Map<String, String>) {
        context.storageDataStore.edit { it[dataKey] = JSONObject(values).toString() }
    }

    suspend fun clear() {
        context.storageDataStore.edit { it.remove(dataKey) }
    }

    companion object {
        const val EDITOR = "editor"

        /** For one owner, as saved. All owners' data is loaded and rewritten together. */
        internal const val MAX_LENGTH = 500_000

        /** [stored] with [key] set. Data that is already too long may still get shorter. */
        internal fun storedWith(stored: String?, key: String, value: String): String {
            val updated = stored.toJsonObject().put(key, value).toString()
            require(updated.length <= MAX_LENGTH || updated.length <= (stored?.length ?: 0)) {
                "Storage is full: a routine can keep about $MAX_LENGTH characters"
            }
            return updated
        }

        /** Where all scripts used to share their data. */
        internal val KEY_SHARED = stringPreferencesKey("data")

        private fun keyFor(owner: String) = stringPreferencesKey("data:$owner")

        /** Gives each of [owners] a copy of the old shared data, then deletes it. Does nothing after the first time. */
        suspend fun migrateShared(context: Context, owners: List<String>) {
            if (KEY_SHARED !in context.storageDataStore.data.first()) return
            context.storageDataStore.edit { prefs ->
                val shared = prefs[KEY_SHARED] ?: return@edit
                owners.map { keyFor(it) }.filter { it !in prefs }.forEach { prefs[it] = shared }
                prefs.remove(KEY_SHARED)
            }
        }

        private fun String?.toJsonObject(): JSONObject =
            runCatching { JSONObject(this ?: "{}") }.getOrDefault(JSONObject())
    }
}
