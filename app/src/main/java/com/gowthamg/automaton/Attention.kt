package com.gowthamg.automaton

/** Why the home list puts a routine first. */
sealed interface Attention {
    /** [labels] are the settings still to be filled in. */
    data class NeedsSetup(val labels: List<String>) : Attention
    data class NeedsAccess(val access: Access) : Attention
    data class Failed(val run: RunRecord) : Attention
}

/**
 * What is wrong with this automation, or null. Setup counts even while it is off, as a new plugin is;
 * the rest only matters for one that is on. [lastRun] is its latest.
 */
fun Automation.attention(lastRun: RunRecord?, missing: Set<Access>): Attention? {
    val unfilled = missingSettings()
    if (unfilled.isNotEmpty()) return Attention.NeedsSetup(unfilled.map { it.label })
    if (!enabled) return null
    ownNeededAccess(missing)?.let { return Attention.NeedsAccess(it) }
    return lastRun?.takeUnless { it.success }?.let { Attention.Failed(it) }
}

class HomeList(val needAttention: List<Pair<Automation, Attention>>, val others: List<Automation>)

/** Each automation in one of the two, in the order given. [runs] must be newest first. */
fun homeList(automations: List<Automation>, runs: List<RunRecord>, missing: Set<Access>): HomeList {
    val found = automations.map { automation ->
        automation to automation.attention(runs.firstOrNull { it.automationId == automation.id }, missing)
    }
    return HomeList(
        needAttention = found.mapNotNull { (automation, attention) -> attention?.let { automation to it } },
        others = found.filter { it.second == null }.map { it.first }
    )
}
