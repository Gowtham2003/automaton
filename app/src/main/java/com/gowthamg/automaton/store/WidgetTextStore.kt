package com.gowthamg.automaton.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.widgetTextDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "widget_text",
    // Starting empty beats crashing every time the file is read
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

private const val MAX_LENGTH = 100

/** What a script passed to `showOnWidget`, as one short line. */
fun cleanWidgetText(text: String): String = text.trim().replace(Regex("\\s+"), " ").take(MAX_LENGTH)

/** The text scripts chose for their widgets, by automation ID. */
class WidgetTextStore(private val context: Context) {

    suspend fun load(): Map<String, String> =
        context.widgetTextDataStore.data.first().asMap().entries.associate { (key, value) -> key.name to value.toString() }

    /** An empty [text] removes it. */
    suspend fun set(automationId: String, text: String) {
        val key = stringPreferencesKey(automationId)
        context.widgetTextDataStore.edit { if (text.isEmpty()) it.remove(key) else it[key] = text }
    }
}
