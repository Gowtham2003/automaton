package com.gowthamg.automaton.model

/** Android may take a while after a restart to start apps, which it only does once the phone is unlocked. */
private const val BOOT_GRACE_MS = 5 * 60_000L

/**
 * Whether Android didn't start Automaton after this restart, as some phones don't unless the user allows it.
 * [boot] counts the phone's restarts: [firstSeen] is the one Automaton was first opened in, [started] the last
 * it was started for, and [dismissed] the last the user was told about and dismissed.
 */
fun bootWasMissed(boot: Int, firstSeen: Int, started: Int, dismissed: Int, uptimeMs: Long): Boolean =
    boot > firstSeen && started < boot && dismissed < boot && uptimeMs >= BOOT_GRACE_MS
