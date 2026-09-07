package com.gowthamg.pulse

/** What the user can allow in Android so that automations work as expected. */
enum class Access { NOTIFICATIONS, BACKGROUND, EXACT_ALARMS }

/** The most important of the [missing] access that these automations need now, or null. */
fun List<Automation>.neededAccess(missing: Set<Access>): Access? {
    val enabled = filter { it.enabled }
    return when {
        enabled.isEmpty() -> null
        Access.BACKGROUND in missing -> Access.BACKGROUND
        Access.EXACT_ALARMS in missing && enabled.any { a -> a.triggers.any { it is Trigger.DailyTime } } ->
            Access.EXACT_ALARMS
        Access.NOTIFICATIONS in missing && enabled.any { (it.permissions ?: suggestPermissions(it.script)).notify } ->
            Access.NOTIFICATIONS
        else -> null
    }
}
