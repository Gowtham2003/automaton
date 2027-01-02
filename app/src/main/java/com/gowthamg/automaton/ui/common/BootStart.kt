package com.gowthamg.automaton.ui.common

/** What the screens need for a phone that may not start Automaton after a restart. */
class BootStart(
    /** Android didn't start it after the last restart. */
    val isMissed: Boolean,
    /** Opens the page where the user can allow it. */
    val onOpen: () -> Unit,
    val onDismiss: () -> Unit
)
