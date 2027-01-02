package com.gowthamg.automaton.access

import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.script.calls
import com.gowthamg.automaton.ui.settings.setupReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessTest {
    private val all = Access.entries.toSet()
    private val network = Automation(name = "Log", triggers = listOf(Trigger.NetworkChange), script = "console.log(1)")
    private val daily = network.copy(triggers = listOf(Trigger.DailyTime(7, 0)))
    private val notifying = network.copy(script = "atm.notify.show('a')")

    @Test fun nothingIsNeededWhileEverythingIsOff() {
        assertNull(emptyList<Automation>().neededAccess(all))
        assertNull(listOf(daily.copy(enabled = false)).neededAccess(all))
    }

    @Test fun runningInTheBackgroundComesFirst() {
        assertEquals(Access.BACKGROUND, listOf(daily).neededAccess(all))
    }

    @Test fun exactAlarmsAreNeededForTimes() {
        val missing = setOf(Access.EXACT_ALARMS)
        assertEquals(Access.EXACT_ALARMS, listOf(network, daily).neededAccess(missing))
        val repeating = network.copy(triggers = listOf(Trigger.Interval(15)))
        assertEquals(Access.EXACT_ALARMS, listOf(repeating).neededAccess(missing))
        assertNull(listOf(network).neededAccess(missing))
    }

    @Test fun aPluginWithoutThePermissionNeedsNoAccessForWhatItCantDo() {
        val cases = listOf(
            Triple("atm.sound.setDoNotDisturb(true)", Access.DO_NOT_DISTURB, Permission.SOUND),
            Triple("atm.display.setBrightness(5)", Access.SYSTEM_SETTINGS, Permission.DISPLAY)
        )
        cases.forEach { (script, access, permission) ->
            val own = network.copy(script = script)
            val refused = own.copy(permissions = Permissions())
            val allowed = own.copy(permissions = Permissions(granted = setOf(permission)))
            assertEquals(access, listOf(own).neededAccess(setOf(access)))
            assertEquals(access, listOf(allowed).neededAccess(setOf(access)))
            assertNull(listOf(refused).neededAccess(setOf(access)))
        }
    }

    @Test fun aPluginNeedsToDisplayOverAppsOnlyOnceItMayOpenWithoutATap() {
        val missing = setOf(Access.DISPLAY_OVER_APPS)
        val own = network.copy(script = "atm.apps.open('Clock')")
        val plugin = own.copy(permissions = Permissions(granted = setOf(Permission.OPEN)))
        assertEquals(Access.DISPLAY_OVER_APPS, listOf(own).neededAccess(missing))
        assertNull(listOf(plugin).neededAccess(missing))
        assertEquals(Access.DISPLAY_OVER_APPS, listOf(plugin.copy(opensWithoutTap = true)).neededAccess(missing))
        // The switch gives no permission of its own
        assertNull(listOf(own.copy(permissions = Permissions(), opensWithoutTap = true)).neededAccess(missing))
    }

    @Test fun locationIsOnlyNeededToRecogniseANamedNetwork() {
        val missing = setOf(Access.WIFI_NAMES)
        val home = network.copy(triggers = listOf(Trigger.Wifi("Home", connected = true)))
        assertEquals(Access.WIFI_NAMES, listOf(home).neededAccess(missing))
        assertNull(listOf(network, network.copy(triggers = listOf(Trigger.Wifi("", true)))).neededAccess(missing))
    }

    @Test fun locationIsNeededByScriptsThatReadTheWifiName() {
        val missing = setOf(Access.WIFI_NAMES)
        val script = network.copy(script = "await atm.network.wifiName()")
        assertEquals(Access.WIFI_NAMES, listOf(script).neededAccess(missing))
        val allowed = Permissions(granted = setOf(Permission.WIFI_NAME))
        assertEquals(Access.WIFI_NAMES, listOf(script.copy(permissions = allowed)).neededAccess(missing))
        assertNull(listOf(script.copy(permissions = Permissions())).neededAccess(missing))
        assertNull(listOf(script.copy(enabled = false)).neededAccess(missing))
        // Reading it once is no reason to follow Wi-Fi in the background
        assertFalse(script.usesWifiNames)
    }

    @Test fun nearbyDevicesAreOnlyNeededForBluetooth() {
        val missing = setOf(Access.BLUETOOTH)
        val car = network.copy(triggers = listOf(Trigger.Bluetooth("AA", "Car", connected = true)))
        assertEquals(Access.BLUETOOTH, listOf(car).neededAccess(missing))
        assertNull(listOf(network, network.copy(triggers = listOf(Trigger.Headphones(true)))).neededAccess(missing))
    }

    @Test fun notificationAccessIsOnlyNeededToReadThem() {
        val missing = setOf(Access.READ_NOTIFICATIONS)
        val chat = network.copy(triggers = listOf(Trigger.AppNotification("com.chat", "")))
        assertEquals(Access.READ_NOTIFICATIONS, listOf(chat).neededAccess(missing))
        assertNull(listOf(notifying, network.copy(triggers = listOf(Trigger.AppNotification("", "")))).neededAccess(missing))
    }

    @Test fun notificationAccessIsNeededByScriptsThatReadWhatIsPlaying() {
        val missing = setOf(Access.READ_NOTIFICATIONS)
        val script = network.copy(script = "await atm.media.nowPlaying()")
        assertEquals(Access.READ_NOTIFICATIONS, listOf(script).neededAccess(missing))
        assertNull(listOf(script.copy(permissions = Permissions())).neededAccess(missing))
        assertNull(listOf(script.copy(enabled = false)).neededAccess(missing))
    }

    @Test fun doNotDisturbIsOnlyNeededByScriptsThatSilenceThePhone() {
        val missing = setOf(Access.DO_NOT_DISTURB)
        assertEquals(Access.DO_NOT_DISTURB, listOf(network.copy(script = "atm.sound.setMode('silent')")).neededAccess(missing))
        assertEquals(Access.DO_NOT_DISTURB, listOf(network.copy(script = "atm.sound.setDoNotDisturb(true)")).neededAccess(missing))
        assertNull(listOf(network.copy(script = "atm.sound.setVolume(0); atm.alarm.ring('a')")).neededAccess(missing))
    }

    @Test fun notificationsAreOnlyNeededByAutomationsThatShowThem() {
        val missing = setOf(Access.NOTIFICATIONS)
        assertEquals(Access.NOTIFICATIONS, listOf(notifying).neededAccess(missing))
        assertNull(listOf(network).neededAccess(missing))
        // A restricted script can't show them, whatever it contains
        assertNull(listOf(notifying.copy(permissions = Permissions())).neededAccess(missing))
    }

    private fun routine(vararg triggers: Trigger, enabled: Boolean = true) =
        Automation(name = "r", triggers = triggers.toList(), script = "", enabled = enabled)

    @Test fun setupWaitsForARoutineThatRunsOnItsOwn() {
        val missing = setOf(Access.BACKGROUND, Access.NOTIFICATIONS)
        val atNight = routine(Trigger.DailyTime(22, 0))
        val both = routine(Trigger.Manual, Trigger.PhoneStart)
        val manual = routine(Trigger.Manual)
        val shared = routine(Trigger.Share)
        val off = routine(Trigger.PhoneStart, enabled = false)

        assertEquals(listOf(atNight, both), listOf(manual, atNight, shared, off, both).awaitingSetup(missing))
        assertEquals(emptyList<Automation>(), listOf(manual, shared, off).awaitingSetup(missing))
        assertEquals(listOf(atNight), listOf(atNight).awaitingSetup(setOf(Access.NOTIFICATIONS)))
        assertEquals(emptyList<Automation>(), listOf(atNight).awaitingSetup(setOf(Access.EXACT_ALARMS)))
    }

    @Test fun setupNamesASingleRoutine() {
        val one = routine(Trigger.PhoneStart)
        assertEquals("To run “r” while the app is closed, Android needs your permission.", setupReason(listOf(one)))
        assertEquals(
            "To run your routines while the app is closed, Android needs your permission.",
            setupReason(listOf(one, one))
        )
    }

    @Test fun routinesYouStartYourselfNeedNoBackgroundRunning() {
        val missing = setOf(Access.BACKGROUND)
        assertNull(listOf(routine(Trigger.Manual), routine(Trigger.Share)).neededAccess(missing))
        assertEquals(Access.BACKGROUND, listOf(routine(Trigger.Manual, Trigger.PhoneStart)).neededAccess(missing))
    }

    @Test
    fun `calls are found through a destructured area, and only there`() {
        assertTrue("const { sound } = atm; sound.setMode('silent')".calls("sound.setMode"))
        assertFalse("soundXsetMode(1)".calls("sound.setMode"))
    }

    @Test fun scriptsThatUseTheCalendarAskForAccess() {
        val missing = setOf(Access.CALENDAR, Access.CALENDAR_EDIT)
        fun needed(code: String, permissions: Permissions? = null) =
            listOf(network.copy(script = code, permissions = permissions)).neededAccess(missing)
        val read = "await atm.calendar.events()"
        val add = "await atm.calendar.add('t', {startTime: 1})"
        assertEquals(Access.CALENDAR, needed(read))
        assertEquals(Access.CALENDAR_EDIT, needed(add))
        // A plugin without the permission can't, whatever it contains
        assertEquals(null, needed(add, Permissions()))
    }

    @Test fun smsAccessIsOnlyNeededByARoutineThatReadsTexts() {
        val missing = setOf(Access.SMS)
        val any = network.copy(triggers = listOf(Trigger.TextMessage(any = true)))
        assertEquals(Access.SMS, listOf(any).neededAccess(missing))
        assertNull(listOf(network.copy(triggers = listOf(Trigger.TextMessage()))).neededAccess(missing))
    }
}
