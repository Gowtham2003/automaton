package com.gowthamg.automaton.script

import org.json.JSONArray

/** Android shows no more than this in a notification. */
internal const val MAX_BUTTONS = 3

/** The labels a script passed to `atm.ask.choice`. */
fun questionButtons(labels: JSONArray): List<String> {
    val buttons = List(labels.length()) { labels.optString(it).trim() }
    require(buttons.size in 1..MAX_BUTTONS) { "ask.choice() needs 1 to $MAX_BUTTONS buttons" }
    require(buttons.none { it.isEmpty() }) { "ask.choice() can't have an empty button" }
    return buttons
}
