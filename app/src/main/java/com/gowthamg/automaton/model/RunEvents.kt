package com.gowthamg.automaton.model

// What started a run: the displayName of its trigger
internal val EVENT_MANUAL = Trigger.Manual.displayName

/** The run was started by another routine, not by a trigger. */
internal const val EVENT_ROUTINE = "routine"

/** Runs the user just started by choosing the automation, so its conditions don't matter. */
internal val USER_EVENTS = setOf(EVENT_MANUAL, Trigger.Share.displayName)

internal val SCREEN_EVENTS = ScreenState.entries.map { Trigger.Screen(it).displayName }.toSet()

/** Runs that follow something the user just did with the phone, so they should see the result. */
internal val SEEN_EVENTS = USER_EVENTS + Trigger.Nfc("", "").displayName
