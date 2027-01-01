package com.gowthamg.automaton.access

import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.contains
import com.gowthamg.automaton.script.calls
import com.gowthamg.automaton.script.functionsNeeding
import com.gowthamg.automaton.script.suggestPermissions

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
        Access.DO_NOT_DISTURB in missing && enabled.any { it.silences } -> Access.DO_NOT_DISTURB
        Access.SYSTEM_SETTINGS in missing && enabled.any { it.changesSettings } -> Access.SYSTEM_SETTINGS
        Access.EXACT_ALARMS in missing && enabled.any { it.isTimed } -> Access.EXACT_ALARMS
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

private val Automation.silences get() = mayCall(Permission.SOUND, Access.DO_NOT_DISTURB)

private val Automation.changesSettings get() = mayCall(Permission.DISPLAY, Access.SYSTEM_SETTINGS)

/** Runs on alarms, which are late without [Access.EXACT_ALARMS]. */
private val Automation.isTimed
    get() = triggers.any {
        it is Trigger.DailyTime || it is Trigger.Sun || it is Trigger.Interval || it is Trigger.CalendarEvent
    }

/** A restricted script without the [permission] can't, whatever it contains. */
private fun Automation.mayCall(permission: Permission, access: Access) =
    permissions?.let { permission in it } != false && script.calls(*functionsNeeding(access))

/** An alarm is stopped from its notification, and what can't be opened from the background is offered in one. */
private val Permissions.usesNotifications get() = Permission.NOTIFY in this || Permission.SOUND in this || Permission.OPEN in this

/** What this automation itself lacks, or null. Running in the background is left out: the home screen asks for it once, for all. */
fun Automation.ownNeededAccess(missing: Set<Access>): Access? = listOf(this).neededAccess(missing - Access.BACKGROUND)
