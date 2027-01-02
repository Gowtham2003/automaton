package com.gowthamg.automaton.access

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import com.gowthamg.automaton.model.Access

/** What to do when the user taps Allow. */
sealed interface AccessStep {
    /** Show Android's dialog for [permissions], and remember under [askedKey] that it was shown. */
    data class Ask(val askedKey: String, val permissions: List<String>) : AccessStep

    /** Open the page in Settings where the user can allow it. */
    data class Open(val page: SettingsPage) : AccessStep
}

enum class SettingsPage {
    APP, APP_NOTIFICATIONS, LOCATION, BATTERY, NOTIFICATION_ACCESS, DO_NOT_DISTURB, SYSTEM_SETTINGS, DISPLAY_OVER_APPS, EXACT_ALARMS
}

/**
 * The next step towards [access], or null if there is nothing left to do. Wi-Fi names take several steps, one
 * each time. [canAsk] says whether Android will still show its dialog for a permission.
 */
// The permissions newer than the oldest supported Android are only asked for where they exist
@SuppressLint("InlinedApi")
fun nextStep(
    access: Access,
    sdk: Int,
    isGranted: (permission: String) -> Boolean,
    canAsk: (permission: String, askedKey: String) -> Boolean,
    isLocationOn: Boolean
): AccessStep? {
    /** The dialog while Android still shows it, then [otherwise]. */
    fun ask(
        permission: String, askedKey: String, otherwise: SettingsPage = SettingsPage.APP,
        permissions: List<String> = listOf(permission)
    ) = if (canAsk(permission, askedKey)) AccessStep.Ask(askedKey, permissions) else AccessStep.Open(otherwise)

    return when (access) {
        Access.NOTIFICATIONS ->
            if (sdk < Build.VERSION_CODES.TIRAMISU) AccessStep.Open(SettingsPage.APP_NOTIFICATIONS)
            else ask(Manifest.permission.POST_NOTIFICATIONS, "asked_notifications", SettingsPage.APP_NOTIFICATIONS)
        Access.BACKGROUND -> AccessStep.Open(SettingsPage.BATTERY)
        Access.WIFI_NAMES -> {
            val fine = Manifest.permission.ACCESS_FINE_LOCATION
            val background = Manifest.permission.ACCESS_BACKGROUND_LOCATION
            // Android only lets apps ask for location all the time once they have it while in use
            when {
                !isGranted(fine) ->
                    ask(fine, "asked_location", permissions = listOf(fine, Manifest.permission.ACCESS_COARSE_LOCATION))
                !isGranted(background) -> ask(background, "asked_background_location")
                !isLocationOn -> AccessStep.Open(SettingsPage.LOCATION)
                else -> null
            }
        }
        Access.BLUETOOTH ->
            if (sdk < Build.VERSION_CODES.S) null
            else ask(Manifest.permission.BLUETOOTH_CONNECT, "asked_bluetooth")
        Access.CALENDAR -> ask(Manifest.permission.READ_CALENDAR, "asked_calendar")
        Access.CALENDAR_EDIT -> ask(
            Manifest.permission.WRITE_CALENDAR, "asked_calendar_edit",
            permissions = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        )
        Access.SMS -> ask(Manifest.permission.RECEIVE_SMS, "asked_sms")
        Access.READ_NOTIFICATIONS -> AccessStep.Open(SettingsPage.NOTIFICATION_ACCESS)
        Access.DO_NOT_DISTURB -> AccessStep.Open(SettingsPage.DO_NOT_DISTURB)
        Access.SYSTEM_SETTINGS -> AccessStep.Open(SettingsPage.SYSTEM_SETTINGS)
        Access.DISPLAY_OVER_APPS -> AccessStep.Open(SettingsPage.DISPLAY_OVER_APPS)
        Access.EXACT_ALARMS ->
            if (sdk < Build.VERSION_CODES.S) null else AccessStep.Open(SettingsPage.EXACT_ALARMS)
    }
}
