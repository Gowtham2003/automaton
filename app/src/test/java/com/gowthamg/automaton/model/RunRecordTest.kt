package com.gowthamg.automaton.model

import com.gowthamg.automaton.ui.activity.startedBy
import com.gowthamg.automaton.ui.activity.summary
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class RunRecordTest {

    private val defaultLocale = Locale.getDefault()

    @Before
    fun useEnglish() = Locale.setDefault(Locale.US)

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private fun run(success: Boolean = true, durationMs: Long? = null, at: Long = 0, scheduledAt: Long? = null) = RunRecord(
        automationId = "rain", automationName = "Rain", triggeredAt = at, success = success, output = "",
        durationMs = durationMs, scheduledAt = scheduledAt
    )

    @Test
    fun everythingIsKeptWhenSaved() {
        val full = run(durationMs = 1_200, at = 5_000, scheduledAt = 4_000).copy(event = "Every hour", output = "Hi")
        val records = listOf(full, run())
        val saved = JSONArray(records.map { RunRecordJson.encode(it) }).toString()
        assertEquals(records, RunRecordJson.decode(JSONArray(saved)))
    }

    @Test
    fun runsSavedByOlderVersionsCanBeRead() {
        val old = JSONObject("""{"id":"1","automationId":"rain","automationName":"Rain","triggeredAt":7,"success":true,"output":""}""")
        val record = RunRecordJson.decode(JSONArray(listOf(old, JSONObject()))).single()
        assertNull(record.durationMs)
        assertNull(record.event)
        assertNull(record.lateMs)
        assertEquals(7, record.finishedAt)
    }

    @Test
    fun damagedRunsAreLeftOutWithoutLosingTheRest() {
        val good = run()
        val wrong = RunRecordJson.encode(good).put("triggeredAt", "then")
        val saved = JSONArray(listOf(3, "x", JSONObject(), wrong, RunRecordJson.encode(good)))
        assertEquals(listOf(good), RunRecordJson.decode(saved))
    }

    @Test
    fun statsUseTheMedian() {
        val stats = RunStats(listOf(run(durationMs = 100), run(durationMs = 300), run(durationMs = 90_000), run()))
        assertEquals(300L, stats.usualDurationMs)
        assertEquals(200L, RunStats(listOf(run(durationMs = 300), run(durationMs = 100))).usualDurationMs)
    }

    @Test
    fun onlyRunsWithATimeCanBeLate() {
        val stats = RunStats(listOf(run(at = 240_000, scheduledAt = 0), run(at = 999_999)))
        assertEquals(240_000L, stats.usualLateMs)
        assertNull(RunStats(listOf(run())).usualLateMs)
        // The clock was set back
        assertEquals(0L, run(at = 1, scheduledAt = 5).lateMs)
    }

    @Test
    fun aRunThatSucceededWithoutOutputIsSilent() {
        assertTrue(run().isSilent)
        assertTrue(run().copy(output = NO_OUTPUT).isSilent)
        assertFalse(run().copy(output = "It is 11°C").isSilent)
        // A failure is never passed over
        assertFalse(run(success = false).isSilent)
    }

    @Test
    fun summaryLeavesOutWhatIsUnknown() {
        assertEquals("1 run, none failed", RunStats(listOf(run())).summary())
        assertEquals("2 runs, 1 failed, usually 1.2 s", RunStats(listOf(run(durationMs = 1_250), run(success = false))).summary())
    }

    @Test
    fun onlyRepeatsNextToEachOtherAreFolded() {
        val rain = run().copy(output = "Dry")
        val runs = listOf(
            rain, rain.copy(output = "Dry\n"), rain.copy(automationName = "Renamed"),
            rain.copy(output = "Wet"),
            rain.copy(automationId = "other", output = "Wet"),
            rain
        )
        assertEquals(listOf(3, 1, 1, 1), runs.foldRepeats().map { it.size })
        assertEquals(runs, runs.foldRepeats().flatten())
        assertEquals(emptyList<List<RunRecord>>(), emptyList<RunRecord>().foldRepeats())
    }

    @Test
    fun failedRunsAreNeverFolded() {
        val failed = run(success = false)
        assertEquals(listOf(1, 1, 1, 2), listOf(run(), failed, failed, run(), run()).foldRepeats().map { it.size })
    }

    @Test
    fun durationsAreShort() {
        assertEquals(
            listOf("20 ms", "999 ms", "1.0 s", "9.9 s", "42 s", "3 min", "3 min 5 s"),
            listOf(20L, 999L, 1_000L, 9_999L, 42_900L, 180_000L, 185_000L).map { durationText(it) }
        )
    }

    @Test
    fun eventsAreShownInWords() {
        assertEquals("You", startedBy("manual"))
        // Its runs have a time they were due, like daily ones
        assertEquals("A calendar event", startedBy(Trigger.CalendarEvent().displayName))
        assertEquals("Time of day", startedBy(Trigger.DailyTime(7, 0).displayName))
        assertEquals("Repeat: every hour", startedBy(Trigger.Interval(60).displayName))
        assertEquals("Charger connected", startedBy(Trigger.Charger(true).displayName))
    }

    @Test
    fun `putting back is not a run`() {
        val failed = run(success = false, at = 1)
        val putBack = run(at = 2).copy(event = EVENT_PUT_BACK)
        val runs = listOf(putBack, failed)
        assertEquals(failed, runs.lastRun(failed.automationId))
        assertEquals(1, RunStats(runs).count)
        assertEquals(1, RunStats(runs).failed)
    }

}
