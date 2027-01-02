package com.gowthamg.automaton.access

import android.Manifest
import com.gowthamg.automaton.model.Access
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextStepTest {

    private val granted = mutableSetOf<String>()
    private var dialogShows = true
    private var isLocationOn = true

    private fun next(access: Access, sdk: Int = 36) =
        nextStep(access, sdk, { it in granted }, { _, _ -> dialogShows }, isLocationOn)

    private val fine = Manifest.permission.ACCESS_FINE_LOCATION
    private val background = Manifest.permission.ACCESS_BACKGROUND_LOCATION

    @Test
    fun `Wi-Fi names are asked for one step at a time`() {
        isLocationOn = false
        assertEquals(
            AccessStep.Ask("asked_location", listOf(fine, Manifest.permission.ACCESS_COARSE_LOCATION)),
            next(Access.WIFI_NAMES)
        )
        granted.add(fine)
        assertEquals(AccessStep.Ask("asked_background_location", listOf(background)), next(Access.WIFI_NAMES))
        granted.add(background)
        assertEquals(AccessStep.Open(SettingsPage.LOCATION), next(Access.WIFI_NAMES))
        isLocationOn = true
        assertNull(next(Access.WIFI_NAMES))
    }

    @Test
    fun `once Android stops showing the dialog, only Settings can change it`() {
        dialogShows = false
        assertEquals(AccessStep.Open(SettingsPage.APP), next(Access.WIFI_NAMES))
        assertEquals(AccessStep.Open(SettingsPage.APP), next(Access.CALENDAR))
        assertEquals(AccessStep.Open(SettingsPage.APP_NOTIFICATIONS), next(Access.NOTIFICATIONS))
    }

    @Test
    fun `opening apps from the background is allowed on a page in Settings`() {
        assertEquals(AccessStep.Open(SettingsPage.DISPLAY_OVER_APPS), next(Access.DISPLAY_OVER_APPS, sdk = 29))
    }

    @Test
    fun `changing the calendar asks to read it too`() {
        assertEquals(
            AccessStep.Ask(
                "asked_calendar_edit",
                listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            ),
            next(Access.CALENDAR_EDIT)
        )
    }

    @Test
    fun `older Android has no dialog for notifications, and nothing for Bluetooth or alarms`() {
        assertEquals(AccessStep.Open(SettingsPage.APP_NOTIFICATIONS), next(Access.NOTIFICATIONS, sdk = 32))
        assertNull(next(Access.BLUETOOTH, sdk = 30))
        assertNull(next(Access.EXACT_ALARMS, sdk = 30))
    }

    @Test
    fun `texts are allowed in a dialog, then in Settings`() {
        assertEquals(AccessStep.Ask("asked_sms", listOf(Manifest.permission.RECEIVE_SMS)), next(Access.SMS))
        dialogShows = false
        assertEquals(AccessStep.Open(SettingsPage.APP), next(Access.SMS))
    }
}
