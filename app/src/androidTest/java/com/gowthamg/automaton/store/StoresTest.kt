package com.gowthamg.automaton.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.RunRecordJson
import com.gowthamg.automaton.model.Skip
import com.gowthamg.automaton.model.SkipReason
import com.gowthamg.automaton.model.Trigger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The stores with damaged data in them. Each test puts back what the app had saved. */
@RunWith(AndroidJUnit4::class)
class StoresTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** The DataStore private to [file]. Only one may exist for a file, so the store's own has to be used. */
    @Suppress("UNCHECKED_CAST")
    private fun dataStore(file: String, getter: String): DataStore<Preferences> =
        Class.forName("com.gowthamg.automaton.store.$file")
            .getDeclaredMethod(getter, Context::class.java)
            .apply { isAccessible = true }
            .invoke(null, context) as DataStore<Preferences>

    private fun restoring(store: DataStore<Preferences>, test: suspend () -> Unit) = runBlocking {
        val saved = store.data.first()
        try {
            store.edit { it.clear() }
            test()
        } finally {
            store.updateData { saved }
        }
    }

    private val runLog get() = dataStore("RunLogStoreKt", "getRunLogDataStore")
    private val records = stringPreferencesKey("records")

    private fun record(n: Int) =
        RunRecord(id = "$n", automationId = "a", automationName = "a", triggeredAt = n.toLong(), success = true, output = "")

    @Test
    fun theRunLogKeepsTheNewestRuns() = restoring(runLog) {
        val store = RunLogStore(context)
        (1..4).forEach { store.append(record(it), capacity = 3) }
        assertEquals(listOf(record(4), record(3), record(2)), store.load())

        val full = JSONArray((RunLogStore.CAPACITY downTo 1).map { RunRecordJson.encode(record(it)) })
        runLog.edit { it[records] = full.toString() }
        store.append(record(1000))
        val kept = store.load()
        assertEquals(RunLogStore.CAPACITY, kept.size)
        assertEquals(record(1000), kept.first())
        assertEquals(record(2), kept.last())
    }

    @Test
    fun aDamagedRunLogStartsAgain() = restoring(runLog) {
        val store = RunLogStore(context)
        listOf("not json", "{}", "[{\"id\":").forEach { damaged ->
            runLog.edit { it[records] = damaged }
            assertEquals(emptyList<RunRecord>(), store.load())
            store.append(record(1))
            assertEquals(listOf(record(1)), store.load())
        }
    }

    @Test
    fun aDamagedRunDoesNotStopTheNextFromBeingSaved() = restoring(runLog) {
        val store = RunLogStore(context)
        val good = RunRecordJson.encode(record(1))
        runLog.edit { it[records] = """[3, null, "x", {}, $good]""" }
        assertEquals(listOf(record(1)), store.load())
        store.append(record(2))
        assertEquals(listOf(record(2), record(1)), store.load())
    }

    @Test
    fun unreadableSkipsAreLeftOut() {
        val skips = dataStore("SkipStoreKt", "getSkipDataStore")
        restoring(skips) {
            val store = SkipStore(context)
            val skip = Skip(5, "Daily time", SkipReason.StillRunning)
            store.set("good", skip)
            skips.edit {
                it[stringPreferencesKey("text")] = "not json"
                it[stringPreferencesKey("empty")] = "{}"
                it[stringPreferencesKey("future")] = """{"at":1,"event":"e","condition":{"type":"FromTheFuture"}}"""
            }
            assertEquals(mapOf("good" to skip), store.load())
            store.set("good", null)
            assertEquals(emptyMap<String, Skip>(), store.load())
        }
    }

    @Test
    fun storageListsItsOwnKeysInOrder() = runBlocking {
        val store = StorageStore(context, "keys-test")
        val other = StorageStore(context, "keys-test-other")
        try {
            store.set("b", "2")
            store.set("a", "1")
            assertEquals(listOf("a", "b"), store.keys())
            assertEquals(emptyList<String>(), other.keys())
        } finally {
            store.clear()
        }
    }

    private val automations get() = dataStore("AutomationStoreKt", "getDataStore")
    private val list = stringPreferencesKey("list")
    private val routine = Automation(id = "ok", name = "ok", triggers = listOf(Trigger.Manual), script = "")

    @Test
    fun savingKeepsEntriesThatCannotBeRead() = restoring(automations) {
        val store = AutomationStore(context)
        automations.edit {
            it[list] = """[{"id":"new","name":"new","script":"","triggers":[{"type":"FromTheFuture"}]}]"""
        }
        assertEquals(emptyList<Automation>(), store.load())
        store.save(listOf(routine))
        assertEquals(listOf(routine), store.load())
        assertEquals(listOf("ok", "new"), store.savedIds())
    }

    @Test
    fun aDamagedListIsSetAsideWhenSavedOver() = restoring(automations) {
        val store = AutomationStore(context)
        val damaged = """[{"id":"x","na"""
        automations.edit { it[list] = damaged }
        assertEquals(emptyList<Automation>(), store.load())
        assertNull(store.savedIds())
        store.save(listOf(routine))
        assertEquals(listOf(routine), store.load())
        val aside = automations.data.first().asMap().filterKeys { it.name.startsWith("damaged") }
        assertTrue(aside.values.toList() == listOf(damaged))
        // Not every automation is known any more, so their data mustn't be cleared away
        assertNull(store.savedIds())
    }
}
