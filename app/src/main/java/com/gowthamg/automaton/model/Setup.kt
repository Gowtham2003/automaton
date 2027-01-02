package com.gowthamg.automaton.model

/*
 * What a routine still needs before it can do its job. Every screen that turns one on, marks it or saves it asks
 * here, so that they agree.
 */

/** What the user still has to give this trigger, or null. Without it, as in a new plugin, it never fires. */
val Trigger.missing: String?
    get() = when {
        this is Trigger.Nfc && tagId.isEmpty() -> "an NFC tag"
        this is Trigger.Sun && !hasLocation -> "a location"
        this is Trigger.AppNotification && !isChosen -> "an app or words"
        this is Trigger.TextMessage && !isChosen -> "a sender or words"
        else -> null
    }

/** The settings to fill in and what the triggers lack, as the user knows them. Empty if it can be turned on. */
fun Automation.missingSetup(): List<String> =
    missingSettings().map { it.label } + triggers.mapNotNull { it.missing }.distinct() +
        listOfNotNull("an end time".takeIf { putBack && triggers.any { it.needsUntil } })

/** The permissions that what starts and limits a routine needs, whatever its script does. */
fun permissionsNeededBy(triggers: List<Trigger>, conditions: Condition.Group): Set<Permission> = buildSet {
    if (triggers.any { it is Trigger.AppNotification }) add(Permission.READ_NOTIFICATIONS)
    if (triggers.any { it is Trigger.TextMessage }) add(Permission.SMS)
    if (triggers.any { it is Trigger.CalendarEvent } || conditions.flatten().any { it is Condition.CalendarEvent }) {
        add(Permission.CALENDAR)
    }
}
