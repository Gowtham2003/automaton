package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.missingSettings

/** What a tap on a routine from outside the app comes to: a tile, widget, shortcut, shared text or NFC tag. */
internal sealed interface Tap {
    data object Run : Tap

    /** It doesn't run, and [message] says why. */
    data class Say(val message: String) : Tap

    data object Ignore : Tap
}

/**
 * For [routine], or null if it was deleted. One that [waitsItsTurn] runs after the run in progress, since each
 * tap brings something new. An unfinished trigger doesn't matter, as the tap itself starts it.
 */
internal fun tap(routine: Automation?, isBusy: Boolean = false, waitsItsTurn: Boolean = false): Tap = when {
    routine == null -> Tap.Say("This routine was deleted")
    !routine.enabled -> Tap.Say("${routine.name} is turned off")
    routine.missingSettings().isNotEmpty() -> Tap.Say("${routine.name} needs setup")
    isBusy && !waitsItsTurn -> Tap.Ignore
    else -> Tap.Run
}
