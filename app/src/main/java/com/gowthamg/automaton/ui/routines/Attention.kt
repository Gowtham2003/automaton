package com.gowthamg.automaton.ui.routines

import com.gowthamg.automaton.access.ownNeededAccess
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.missingSettings
import com.gowthamg.automaton.model.nextAlarm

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

/** The groups of the home list, in the order shown. Each says when its routines run. */
enum class HomeGroup(val title: String) {
    NEEDS_ATTENTION("Needs attention"),
    ON_A_SCHEDULE("On a schedule"),
    WHEN_SOMETHING_HAPPENS("When something happens"),
    WHEN_YOU_START_IT("When you start it"),
    TURNED_OFF("Turned off")
}

/** A schedule counts before other triggers, and those before the user's own start. */
private val Automation.homeGroup: HomeGroup get() = when {
    !enabled -> HomeGroup.TURNED_OFF
    triggers.any { it is Trigger.DailyTime || it is Trigger.Interval || it is Trigger.Sun } -> HomeGroup.ON_A_SCHEDULE
    triggers.all { it is Trigger.Manual || it is Trigger.Share } -> HomeGroup.WHEN_YOU_START_IT
    else -> HomeGroup.WHEN_SOMETHING_HAPPENS
}

/**
 * Each automation in one group, with what is wrong with it, without the empty groups. Scheduled ones
 * are soonest first, the others in the order given. [runs] must be newest first.
 */
fun homeList(
    automations: List<Automation>,
    runs: List<RunRecord>,
    missing: Set<Access>,
    nowMs: Long
): Map<HomeGroup, List<Pair<Automation, Attention?>>> {
    val groups = automations
        .map { automation -> automation to automation.attention(runs.firstOrNull { it.automationId == automation.id }, missing) }
        .groupBy { (automation, attention) -> if (attention != null) HomeGroup.NEEDS_ATTENTION else automation.homeGroup }
    return HomeGroup.entries.mapNotNull { group ->
        val routines = groups[group] ?: return@mapNotNull null
        group to if (group != HomeGroup.ON_A_SCHEDULE) routines
        else routines.sortedBy { nextAlarm(it.first.triggers, nowMs) ?: Long.MAX_VALUE }
    }.toMap()
}
