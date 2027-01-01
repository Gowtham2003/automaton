package com.gowthamg.automaton.engine

import com.gowthamg.automaton.model.Automation
import java.util.UUID

/** Short enough for a toast, which Android cuts off after two lines. */
fun failureMessage(name: String, error: String): String = "$name failed: ${error.trim().lineSequence().first()}"

/** The most routines one can start after another, counting the first. */
private const val MAX_CHAIN = 3

/**
 * The routine a script asks to run by its ID or name, as [wanted]. [chain] has the IDs of the routines that led to
 * the script, ending with its own, and is empty for the Playground. Throws with what keeps it from running, which
 * also makes a loop of routines impossible.
 */
internal fun routineToRun(automations: List<Automation>, wanted: String, chain: List<String>): Automation {
    val target = automations.firstOrNull { it.id == wanted } ?: run {
        val named = automations.filter { it.name.equals(wanted, ignoreCase = true) }
        check(named.size < 2) { "More than one routine is called “$wanted”" }
        checkNotNull(named.firstOrNull()) {
            if (runCatching { UUID.fromString(wanted) }.isSuccess) "The routine to run was deleted"
            else "There is no routine called “$wanted”"
        }
    }
    check(target.id != chain.lastOrNull()) { "A routine can't run itself" }
    check(target.id !in chain) { "“${target.name}” already ran in this chain of routines, so it would loop" }
    check(chain.size < MAX_CHAIN) { "Routines can only run each other $MAX_CHAIN deep" }
    check(target.enabled) { "“${target.name}” is turned off" }
    return target
}
