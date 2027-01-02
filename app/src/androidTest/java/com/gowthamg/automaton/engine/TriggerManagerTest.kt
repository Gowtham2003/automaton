package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.store.HeldStore
import android.Manifest
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.datastore.preferences.core.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.BatteryCondition
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.contains
import com.gowthamg.automaton.store.StorageStore
import com.gowthamg.automaton.store.storageDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Changes the device's battery and network state, so run it on an emulator. */
@RunWith(AndroidJUnit4::class)
class TriggerManagerTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var manager: TriggerManager

    @Before
    fun setUp() = onMain {
        manager = TriggerManager(instrumentation.targetContext, scope)
        delay(1_000)  // initial load
    }

    @After
    fun tearDown() {
        shell("dumpsys battery reset")
        shell("cmd connectivity airplane-mode disable")
        onMain {
            manager.automations.map { it.id }.forEach { manager.remove(it) }
            delay(500)  // persist
            manager.close()
            scope.cancel()
        }
    }

    @Test
    fun routinesAreOnlyCalledLoadedOnceTheyAreRead() = onMain {
        val fresh = TriggerManager(instrumentation.targetContext, scope)
        assertFalse(fresh.isLoaded)
        delay(1_000)
        assertTrue(fresh.isLoaded)
        fresh.close()
    }

    @Test
    fun concurrentFirstRunsShareOneSandbox() = onMain {
        val results = (1..4).map { n -> async { manager.runScript("console.log($n)") } }.awaitAll()
        assertEquals(listOf("1", "2", "3", "4"), results.map { it.single().text })
    }

    @Test
    fun scriptsRunAgainAfterOneExhaustsMemory() = onMain {
        val crashed = manager.runScript("const a = []; while (true) a.push(new Array(1e6).fill(1.5));")
        assertTrue("expected an error, got $crashed", crashed.last().isError)
        assertEquals("alive", manager.runScript("console.log('alive')").single().text)
    }

    @Test
    fun scriptsRunAgainAfterSandboxProcessDies() = onMain {
        assertEquals("before", manager.runScript("console.log('before')").single().text)
        val pid = sandboxPid()
        assertTrue("sandbox process not found", pid.isNotEmpty())

        shell("am crash $pid")
        delay(3_000)
        assertTrue("sandbox process is still alive", sandboxPid() != pid)
        assertEquals("after", manager.runScript("console.log('after')").single().text)
    }

    @Test
    fun storageIsSeparatePerOwnerAndMigratedOnce() = onMain {
        val context = instrumentation.targetContext
        suspend fun read(owner: String) =
            manager.runScript("console.log(await atm.storage.get('k'))", storageOwner = owner).single().text
        try {
            context.storageDataStore.edit { it[StorageStore.KEY_SHARED] = """{"k":"shared"}""" }
            StorageStore.migrateShared(context, listOf("a", "b"))
            manager.runScript("await atm.storage.set('k', 'changed')", storageOwner = "a")
            StorageStore.migrateShared(context, listOf("a", "b", "c"))

            assertEquals(listOf("changed", "shared", "null"), listOf("a", "b", "c").map { read(it) })
        } finally {
            listOf("a", "b", "c").forEach { StorageStore(context, it).clear() }
        }
    }

    private fun timeout() = android.provider.Settings.System.getInt(
        instrumentation.targetContext.contentResolver, android.provider.Settings.System.SCREEN_OFF_TIMEOUT
    )

    /** A routine that shortens the screen timeout while charging, saved with the phone unplugged. */
    private suspend fun addPutBackRoutine(): Automation {
        shell("appops set ${instrumentation.targetContext.packageName} WRITE_SETTINGS allow")
        shell("settings put system screen_off_timeout 60000")
        shell("dumpsys battery unplug")
        delay(3_000)
        val actions = listOf<Action>(Action.SetScreenTimeout(15))
        val automation = Automation(
            name = "Quick sleep", triggers = listOf(Trigger.Charger(connected = true)),
            script = actions.toScript(), actions = actions, putBack = true
        )
        manager.add(automation)
        delay(1_000)
        return automation
    }

    @Test
    fun whatARoutineChangedIsPutBackWhenItsTriggerEnds() = onMain {
        addPutBackRoutine()
        shell("dumpsys battery set ac 1")
        delay(8_000)
        assertEquals(15_000, timeout())
        shell("dumpsys battery unplug")
        delay(6_000)
        assertEquals(60_000, timeout())
        assertTrue(manager.runLogs.first().output.startsWith("Put back: screen timeout"))
    }

    @Test
    fun aWindowThatStartsAfterItsEndIsPutBackAtOnce() = onMain {
        val context = instrumentation.targetContext
        shell("appops set ${context.packageName} WRITE_SETTINGS allow")
        shell("settings put system screen_off_timeout 60000")
        // Due ten minutes ago and over five minutes ago
        val now = java.util.Calendar.getInstance()
        now.set(java.util.Calendar.SECOND, 0)
        now.set(java.util.Calendar.MILLISECOND, 0)
        val due = now.timeInMillis - 10 * 60_000
        fun minutes(ms: Long) = java.util.Calendar.getInstance().apply { timeInMillis = ms }
            .let { it.get(java.util.Calendar.HOUR_OF_DAY) to it.get(java.util.Calendar.MINUTE) }
        val (hour, minute) = minutes(due)
        val (endHour, endMinute) = minutes(due + 5 * 60_000)
        val actions = listOf<Action>(Action.SetScreenTimeout(15))
        val automation = Automation(
            name = "Late", triggers = listOf(Trigger.DailyTime(hour, minute, until = endHour * 60 + endMinute)),
            script = actions.toScript(), actions = actions, putBack = true
        )
        manager.add(automation)
        delay(1_000)
        context.getSharedPreferences("alarms", android.content.Context.MODE_PRIVATE)
            .edit().putLong(automation.id, due).commit()
        manager.fireAlarmById(automation.id)
        delay(8_000)
        assertEquals(60_000, timeout())
        assertTrue(manager.runLogs.first().output.startsWith("Put back: screen timeout"))
    }

    // A screen trigger skips a start while the routine runs, which leaves the End before it out of date
    @Test
    fun anEndIsIgnoredOnceItsTriggerHasFiredAgain() = onMain {
        shell("appops set ${instrumentation.targetContext.packageName} WRITE_SETTINGS allow")
        shell("settings put system screen_off_timeout 60000")
        shell("input keyevent KEYCODE_WAKEUP")
        val actions = listOf<Action>(Action.SetScreenTimeout(15), Action.Wait(20))
        manager.add(
            Automation(
                name = "Screen off", triggers = listOf(Trigger.Screen(ScreenState.OFF)),
                script = actions.toScript(), actions = actions, putBack = true
            )
        )
        delay(2_000)
        shell("input keyevent KEYCODE_SLEEP")
        delay(6_000)
        shell("input keyevent KEYCODE_WAKEUP")
        delay(4_000)
        shell("input keyevent KEYCODE_SLEEP")
        delay(20_000)
        val after = timeout()
        shell("input keyevent KEYCODE_WAKEUP")
        assertEquals(15_000, after)
    }

    @Test
    fun whatIsHeldForATriggerTheRoutineNoLongerHasIsPutBack() = onMain {
        val automation = addPutBackRoutine()
        shell("dumpsys battery set ac 1")
        delay(8_000)
        assertEquals(15_000, timeout())
        manager.close()
        // As if an update had changed how the trigger is saved
        val store = HeldStore(instrumentation.targetContext)
        val held = store.held
        store.held = held.copy(starts = mapOf(automation.id to mapOf("old form" to 1L)))
        manager = TriggerManager(instrumentation.targetContext, scope)
        delay(6_000)
        assertEquals(60_000, timeout())
    }

    @Test
    fun turningARoutineOffPutsBackAtOnce() = onMain {
        val automation = addPutBackRoutine()
        shell("dumpsys battery set ac 1")
        delay(8_000)
        assertEquals(15_000, timeout())
        manager.update(automation.copy(enabled = false))
        delay(1_000)
        assertEquals(60_000, timeout())
    }

    @Test
    fun eachBatteryTriggerOfAnAutomationFires() = onMain {
        shell("dumpsys battery unplug")
        shell("dumpsys battery set level 50")
        delay(2_000)
        addAutomation(
            listOf(
                Trigger.BatteryLevel(20, BatteryCondition.BELOW),
                Trigger.BatteryLevel(80, BatteryCondition.ABOVE)
            ),
            "console.log(atm.context.trigger.label)"
        )
        for (level in listOf(90, 10)) {
            shell("dumpsys battery set level $level")
            delay(2_000)
        }
        assertEquals(listOf("Battery above 80%", "Battery below 20%"), outputs())
    }

    @Test
    fun batteryFiresOncePerCrossing() = onMain {
        shell("dumpsys battery unplug")
        shell("dumpsys battery set level 50")
        delay(2_000)
        addAutomation(listOf(Trigger.BatteryLevel(20, BatteryCondition.BELOW)), "const t = atm.context.trigger; console.log(t.level, t.type, t.direction, t.threshold)")

        for (level in listOf(19, 18, 30, 15)) {
            shell("dumpsys battery set level $level")
            delay(2_000)
        }
        assertEquals(listOf("19 battery below 20", "15 battery below 20"), outputs())
    }

    @Test
    fun chargerFiresOncePerSettledChange() = onMain {
        shell("dumpsys battery unplug")
        delay(2_000)
        addAutomation(
            listOf(Trigger.Charger(connected = true), Trigger.Charger(connected = false)),
            "console.log(atm.context.trigger.label)"
        )
        delay(4_000)
        assertEquals("registering must not fire", emptyList<String>(), outputs())

        shell("dumpsys battery set ac 1")
        delay(5_000)
        // A brief drop isn't a change
        shell("dumpsys battery unplug")
        delay(500)
        shell("dumpsys battery set ac 1")
        delay(5_000)
        shell("dumpsys battery unplug")
        delay(5_000)
        assertEquals(listOf("Charger connected", "Charger disconnected"), outputs())
    }

    @Test
    fun networkFiresOncePerChange() = onMain {
        addAutomation(listOf(Trigger.NetworkChange), "const t = atm.context.trigger; console.log(t.connected, t.type, t.network)")
        delay(5_000)
        assertEquals("registering must not fire", emptyList<String>(), outputs())

        shell("cmd connectivity airplane-mode enable")
        delay(8_000)
        assertEquals(listOf("false network none"), outputs())

        shell("cmd connectivity airplane-mode disable")
        delay(25_000)
        assertEquals("false network none", outputs().first())
        assertTrue(outputs().last().startsWith("true network "))
    }

    @Test
    fun runsAreRecordedFromTheirStart() = onMain {
        addAutomation(listOf(Trigger.Manual), "await atm.time.sleep(2000)")
        val before = System.currentTimeMillis()
        manager.runNow(manager.automations.single { it.id == automationId })
        val after = System.currentTimeMillis()
        delay(6_000)

        val run = manager.runLogs.single { it.automationId == automationId }
        assertTrue("not its start: $run", run.triggeredAt in before..after)
        assertTrue("wrong duration: $run", run.durationMs!! in 2_000..6_000)
        assertEquals("manual", run.event)
        assertEquals(null, run.scheduledAt)
    }

    private var automationId = ""

    @Test
    fun removingACalendarTriggerForgetsWhatItRan() = onMain {
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.READ_CALENDAR)
        val state = context.getSharedPreferences("calendar", Context.MODE_PRIVATE)
        addAutomation(listOf(Trigger.CalendarEvent()), "")
        delay(2_000)
        assertTrue(state.contains(automationId))

        manager.update(manager.automations.single { it.id == automationId }.copy(triggers = listOf(Trigger.Manual)))
        delay(2_000)
        assertFalse(state.contains(automationId))
    }

    private fun addAutomation(triggers: List<Trigger>, script: String) {
        val automation = Automation(name = "test", triggers = triggers, script = script)
        automationId = automation.id
        manager.add(automation)
    }

    /** Script outputs, oldest first. */
    private fun outputs() =
        manager.runLogs.filter { it.automationId == automationId }.map { it.output }.reversed()

    private fun onMain(block: suspend CoroutineScope.() -> Unit) =
        runBlocking { withContext(Dispatchers.Main, block) }

    // The process is named after the app on newer Android, and after WebView on Android 14
    private fun sandboxPid() = shell("pgrep -f js_sandboxed_process").trim()

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes().decodeToString() }
}
