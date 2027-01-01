package com.gowthamg.automaton

import com.gowthamg.automaton.script.functionsNeeding

/** What the user can allow in Android so that automations work as expected. */
enum class Access {
    NOTIFICATIONS, BACKGROUND, EXACT_ALARMS,

    /** Location, all the time and turned on: Android treats the name of a Wi-Fi network as a location. */
    WIFI_NAMES,

    /** "Nearby devices" on Android 12+, which older versions allow without asking. */
    BLUETOOTH,

    /** Reading the calendar, for triggers, conditions and scripts. */
    CALENDAR,

    /** Reading and changing the calendar, for scripts that add events. */
    CALENDAR_EDIT,

    /** "Notification access": what other apps' notifications say, and what they are playing. */
    READ_NOTIFICATIONS,

    /** Lets scripts silence the phone. */
    DO_NOT_DISTURB,

    /** "Modify system settings": the screen's brightness and timeout. */
    SYSTEM_SETTINGS
}

/** The most important of the [missing] access that these automations need now, or null. */
fun List<Automation>.neededAccess(missing: Set<Access>): Access? {
    val enabled = filter { it.enabled }
    return when {
        enabled.isEmpty() -> null
        Access.BACKGROUND in missing && enabled.any { it.runsOnItsOwn } -> Access.BACKGROUND
        Access.WIFI_NAMES in missing && enabled.any { it.usesWifiNames || it.readsWifiName } ->
            Access.WIFI_NAMES
        Access.BLUETOOTH in missing && enabled.any { a -> a.triggers.any { it is Trigger.Bluetooth } } -> Access.BLUETOOTH
        Access.CALENDAR in missing && enabled.any { it.usesCalendar || it.readsCalendarEvents } ->
            Access.CALENDAR
        Access.CALENDAR_EDIT in missing && enabled.any { it.addsCalendarEvents } -> Access.CALENDAR_EDIT
        Access.READ_NOTIFICATIONS in missing && enabled.any { it.readsNotifications || it.readsNowPlaying } ->
            Access.READ_NOTIFICATIONS
        Access.DO_NOT_DISTURB in missing &&
            enabled.any { it.script.calls(*functionsNeeding(Access.DO_NOT_DISTURB)) } -> Access.DO_NOT_DISTURB
        Access.SYSTEM_SETTINGS in missing &&
            enabled.any { it.script.calls(*functionsNeeding(Access.SYSTEM_SETTINGS)) } -> Access.SYSTEM_SETTINGS
        Access.EXACT_ALARMS in missing && enabled.any { a -> a.triggers.any { it is Trigger.DailyTime || it is Trigger.Sun || it is Trigger.CalendarEvent } } ->
            Access.EXACT_ALARMS
        Access.NOTIFICATIONS in missing &&
            enabled.any { (it.permissions ?: suggestPermissions(it.script)).usesNotifications } -> Access.NOTIFICATIONS
        else -> null
    }
}

/**
 * The routines that run on their own, if running in the background or showing notifications isn't allowed yet.
 * Empty if there is nothing to set up for them.
 */
fun List<Automation>.awaitingSetup(missing: Set<Access>): List<Automation> {
    if (Access.BACKGROUND !in missing && Access.NOTIFICATIONS !in missing) return emptyList()
    return filter { it.enabled && it.runsOnItsOwn }
}

/** Has a trigger other than the user starting it, so Android must not stop Automaton. */
private val Automation.runsOnItsOwn get() = triggers.any { it !is Trigger.Manual && it !is Trigger.Share }

private val Automation.readsNowPlaying get() = mayCall(Permission.NOW_PLAYING, Access.READ_NOTIFICATIONS)

private val Automation.readsWifiName get() = mayCall(Permission.WIFI_NAME, Access.WIFI_NAMES)

private val Automation.readsCalendarEvents get() = mayCall(Permission.CALENDAR, Access.CALENDAR)

private val Automation.addsCalendarEvents get() = mayCall(Permission.CALENDAR_ADD, Access.CALENDAR_EDIT)

/** A restricted script without the [permission] can't, whatever it contains. */
private fun Automation.mayCall(permission: Permission, access: Access) =
    permissions?.let { permission in it } != false && script.calls(*functionsNeeding(access))

/** An alarm is stopped from its notification, and what can't be opened from the background is offered in one. */
private val Permissions.usesNotifications get() = Permission.NOTIFY in this || Permission.SOUND in this || Permission.OPEN in this

/** What this automation itself lacks, or null. Running in the background is left out: the home screen asks for it once, for all. */
fun Automation.ownNeededAccess(missing: Set<Access>): Access? = listOf(this).neededAccess(missing - Access.BACKGROUND)
