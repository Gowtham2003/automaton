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

/** The order to ask in: what more routines depend on comes first. */
internal val ACCESS_ORDER = listOf(
    Access.BACKGROUND, Access.WIFI_NAMES, Access.BLUETOOTH, Access.CALENDAR, Access.CALENDAR_EDIT,
    Access.SMS,
    Access.READ_NOTIFICATIONS, Access.DO_NOT_DISTURB, Access.SYSTEM_SETTINGS, Access.DISPLAY_OVER_APPS,
    Access.EXACT_ALARMS,
    Access.NOTIFICATIONS
)

/** The most important of the [missing] access that these automations need now, or null. */
fun List<Automation>.neededAccess(missing: Set<Access>): Access? {
    val enabled = filter { it.enabled }
    return ACCESS_ORDER.firstOrNull { access -> access in missing && enabled.any { it.needs(access) } }
}

/** Because of what starts or limits it, or what its script calls. */
private fun Automation.needs(access: Access): Boolean {
    // Until the user lets a plugin open things without a tap, it only offers them in a notification
    if (access == Access.DISPLAY_OVER_APPS && permissions != null && !opensWithoutTap) return false
    return mayCall(script, permissions, access) || usedBy(access)
}

private fun Automation.usedBy(access: Access): Boolean = when (access) {
    Access.BACKGROUND -> runsOnItsOwn
    Access.WIFI_NAMES -> usesWifiNames
    Access.BLUETOOTH -> triggers.any { it is Trigger.Bluetooth }
    Access.CALENDAR -> usesCalendar
    Access.READ_NOTIFICATIONS -> readsNotifications
    Access.SMS -> readsTexts
    Access.EXACT_ALARMS -> isTimed
    Access.NOTIFICATIONS -> (permissions ?: suggestPermissions(script)).usesNotifications
    Access.CALENDAR_EDIT, Access.DO_NOT_DISTURB, Access.SYSTEM_SETTINGS, Access.DISPLAY_OVER_APPS -> false
}

/** The access that [script] needs for what it calls. With [permissions], only what it is allowed to call. */
fun scriptAccess(script: String, permissions: Permissions? = null): List<Access> =
    ACCESS_ORDER.filter { mayCall(script, permissions, it) }

/**
 * The routines that run on their own, if running in the background or showing notifications isn't allowed yet.
 * Empty if there is nothing to set up for them.
 */
fun List<Automation>.awaitingSetup(missing: Set<Access>): List<Automation> {
    if (Access.BACKGROUND !in missing && Access.NOTIFICATIONS !in missing) return emptyList()
    return filter { it.enabled && it.runsOnItsOwn }
}

/** Whether any enabled routine has to run without the user starting it. */
fun List<Automation>.anyRunsOnItsOwn(): Boolean = any { it.enabled && it.runsOnItsOwn }

/** Has a trigger other than the user starting it, so Android must not stop Automaton. */
private val Automation.runsOnItsOwn get() = triggers.any { it !is Trigger.Manual && it !is Trigger.Share }

/** Runs on alarms, which are late without [Access.EXACT_ALARMS]. */
private val Automation.isTimed
    get() = triggers.any {
        it is Trigger.DailyTime || it is Trigger.Sun || it is Trigger.Interval || it is Trigger.CalendarEvent
    }

/** The permission that lets a script call what needs this access, or null if no function does. */
private val Access.scriptPermission
    get() = when (this) {
        Access.WIFI_NAMES -> Permission.WIFI_NAME
        Access.CALENDAR -> Permission.CALENDAR
        Access.CALENDAR_EDIT -> Permission.CALENDAR_ADD
        Access.READ_NOTIFICATIONS -> Permission.NOW_PLAYING
        Access.DO_NOT_DISTURB -> Permission.SOUND
        Access.SYSTEM_SETTINGS -> Permission.DISPLAY
        Access.DISPLAY_OVER_APPS -> Permission.OPEN
        Access.BACKGROUND, Access.BLUETOOTH, Access.SMS, Access.EXACT_ALARMS, Access.NOTIFICATIONS -> null
    }

/** A restricted script without the permission can't, whatever it contains. */
private fun mayCall(script: String, permissions: Permissions?, access: Access): Boolean {
    val permission = access.scriptPermission ?: return false
    return permissions?.let { permission in it } != false && script.calls(*functionsNeeding(access))
}

/** An alarm is stopped from its notification, and what can't be opened from the background is offered in one. */
private val Permissions.usesNotifications get() = Permission.NOTIFY in this || Permission.SOUND in this || Permission.OPEN in this

/** What this automation itself lacks, or null. Running in the background is left out: the home screen asks for it once, for all. */
fun Automation.ownNeededAccess(missing: Set<Access>): Access? = listOf(this).neededAccess(missing - Access.BACKGROUND)
