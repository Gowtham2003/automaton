package com.gowthamg.automaton.engine

/** Counts how often triggers fire, to tell an End that a later start has overtaken. Main-thread only. */
internal class Starts {
    private val counts = mutableMapOf<Pair<String, String>, Int>()

    fun fired(routine: String, trigger: String) {
        counts.merge(routine to trigger, 1, Int::plus)
    }

    /** Call when an End is seen. The result says whether its trigger hasn't fired since. */
    fun watch(): (routine: String, trigger: String) -> Boolean {
        val seen = counts.toMap()
        return { routine, trigger -> counts[routine to trigger] == seen[routine to trigger] }
    }
}
