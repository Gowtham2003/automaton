package com.gowthamg.automaton.phone

/**
 * What the app around the engine does for it and its runs: reaching the user, who may or may not be looking.
 * Main thread only. [None] does nothing, and leaves questions unanswered.
 */
interface RunHost {
    val isAppForeground: Boolean get() = true

    /** [byUser] if it's about something the user just did, so they should see it even outside the app. */
    fun toast(text: String, byUser: Boolean) {}

    /** A notification with the [tag] of one that is showing replaces it. */
    fun notify(title: String, body: String, tag: String?, url: String?) {}
    fun removeNotification(tag: String) {}
    fun alarm(title: String, body: String) {}

    /** The button that was tapped, or null without an answer within [maxMs]. */
    suspend fun ask(question: String, text: String, buttons: List<String>, maxMs: Long): String? = null

    /** The typed reply, or null without one within [maxMs]. */
    suspend fun askText(question: String, text: String, maxMs: Long): String? = null

    /** A routine's run is over. */
    fun routineRan(name: String) {}

    object None : RunHost
}
