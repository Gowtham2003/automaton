package com.gowthamg.automaton.model

// What started a run: the displayName of its trigger
internal val EVENT_MANUAL = Trigger.Manual.displayName

/** The run was started by another routine, not by a trigger. */
internal const val EVENT_ROUTINE = "routine"

/** The record of a routine putting back what it changed, which isn't a run of its script. */
internal const val EVENT_PUT_BACK = "put back"

/** Runs the user just started by choosing the automation, so its conditions don't matter. */
internal val USER_EVENTS = setOf(EVENT_MANUAL, Trigger.Share.displayName)

internal val SCREEN_EVENTS = ScreenState.entries.map { Trigger.Screen(it).displayName }.toSet()

/** Runs that follow something the user just did with the phone, so they should see the result. */
internal val SEEN_EVENTS = USER_EVENTS + Trigger.Nfc("", "").displayName

/**
 * Whether apps and links a run opens must wait for a tap on a notification. "Display over other apps" is
 * allowed for all of Automaton, so a restricted script also needs the user's yes for its own routine, and even
 * then only links to the websites it may connect to: a link can carry data anywhere. [link] is null for an app.
 */
internal fun opensOnlyByTap(
    permissions: Permissions?, opensWithoutTap: Boolean, link: String?, event: String?, inForeground: Boolean
): Boolean {
    if (permissions == null || event in SEEN_EVENTS || inForeground) return false
    return !opensWithoutTap || link != null && !permissions.allowsLink(link)
}

/** What kind of thing started a run, as far as its event tells. [OTHER] events read well as they are. */
internal enum class EventKind { USER, SHARE, PHONE_START, NFC, NOTIFICATION, TEXT_MESSAGE, CALENDAR, ROUTINE, REPEAT, DAILY, OTHER }

// The digits are the phone's own, which needn't be 0 to 9
private val DAILY_EVENT = Regex("""\p{Nd}{2}:\p{Nd}{2} daily""")

internal fun eventKind(event: String): EventKind = when (event) {
    EVENT_MANUAL -> EventKind.USER
    Trigger.Share.displayName -> EventKind.SHARE
    Trigger.PhoneStart.displayName -> EventKind.PHONE_START
    Trigger.Nfc("", "").displayName -> EventKind.NFC
    Trigger.AppNotification("", "").displayName -> EventKind.NOTIFICATION
    Trigger.CalendarEvent().displayName -> EventKind.CALENDAR
    Trigger.TextMessage().displayName -> EventKind.TEXT_MESSAGE
    EVENT_ROUTINE -> EventKind.ROUTINE
    in INTERVALS.map { Trigger.Interval(it).displayName } -> EventKind.REPEAT
    else -> if (DAILY_EVENT.matches(event)) EventKind.DAILY else EventKind.OTHER
}
