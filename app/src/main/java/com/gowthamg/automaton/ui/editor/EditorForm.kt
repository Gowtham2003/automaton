package com.gowthamg.automaton.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.IDEAS
import com.gowthamg.automaton.model.Idea
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.canEnd
import com.gowthamg.automaton.model.cleaned
import com.gowthamg.automaton.model.missing
import com.gowthamg.automaton.model.needsUntil
import com.gowthamg.automaton.model.problem
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.store.AutomationJson
import com.gowthamg.automaton.ui.action.ACTIONS_PROBLEM
import com.gowthamg.automaton.ui.action.ActionDraftsSaver
import com.gowthamg.automaton.ui.action.toDrafts
import com.gowthamg.automaton.ui.common.Draft
import com.gowthamg.automaton.ui.common.draftsSaver
import com.gowthamg.automaton.ui.condition.ConditionsSaver

const val DEFAULT_AUTOMATION_SCRIPT =
    "// atm.context.trigger tells what started the routine\natm.notify.toast(atm.context.trigger.type);"

/** The keys of the parts of the form that a problem can be shown at, besides a setting or a draft. */
internal const val NAME_PROBLEM = "name"
internal const val TRIGGERS_PROBLEM = "triggers"

/** What saving the form comes to. */
internal sealed interface SaveAttempt {
    /** The form isn't complete; [problem] is the key of the first part that is wrong, in the order of the form. */
    class Wrong(val problem: Any) : SaveAttempt

    /** [secrets] are the newly typed ones, which aren't in [automation] yet. */
    class Ready(val automation: Automation, val secrets: Map<String, String>) : SaveAttempt
}

/**
 * What the editor is filling in, and the rules for it. A new routine (null [automation]) is made of actions, or of
 * code if there is a [newScript]. [newIdea] is what the user chose to start from.
 */
internal class EditorForm(
    automation: Automation?,
    private val newScript: String?,
    private val isSetup: Boolean,
    routineIds: Set<String>,
    private val newIdea: Idea? = null
) {
    /** The routine being edited as it is now, which can change while the form is open. */
    var automation by mutableStateOf(automation)

    /** The routines that a "Run a routine" action can name. */
    var routineIds by mutableStateOf(routineIds)

    private val settings: List<Setting> get() = automation?.settings.orEmpty()
    private val initialTriggers: List<Trigger> get() = automation?.triggers.orEmpty()
    private val initialScript get() = automation?.script ?: newScript.orEmpty()
    private val initialUsesActions get() = automation.let { if (it == null) newScript == null else it.actions != null }
    private val initialActions: List<Action> get() = automation?.actions.orEmpty()
    private val initialConditions get() = automation?.conditions ?: NO_CONDITIONS
    private val initialInputs = settings.filter { it.type != SettingType.SECRET }
        .associate { it.key to it.inputFor(automation?.settingValues?.get(it.key) ?: it.default) }

    var name by mutableStateOf(automation?.name.orEmpty())
    var script by mutableStateOf(initialScript)
    var usesActions by mutableStateOf(initialUsesActions)
        private set
    val actionDrafts = initialActions.toDrafts(routineIds)
    val triggers = initialTriggers.map { Draft(it, isOpen = it.missing != null) }.toMutableStateList()
    var conditions by mutableStateOf(initialConditions)
    val inputs = mutableStateMapOf<String, String>().apply { putAll(initialInputs) }

    /** The "Put it back when it ends" switch, which only counts while [showsPutBack]. */
    var putBack by mutableStateOf(automation?.putBack ?: false)
    val showsPutBack get() = triggers.any { it.value.canEnd }

    /** Kept out of [saver]: saved state is handed to the system unencrypted. */
    val secrets = mutableStateMapOf<String, String>()

    /** Set once saving has failed, so that parts aren't marked as wrong before the user tried. */
    var showProblems by mutableStateOf(false)
        private set

    /** The mistakes found in code, by the script they are in, so they are gone once it changes. */
    val syntaxProblems = mutableStateMapOf<String, String>()
    private var isIdeaUsed = false

    // Someone else's script stays code, so that it also stays restricted
    val canUseActions get() = automation?.permissions == null

    val actions: List<Action> get() = actionDrafts.map { it.value }

    val chosenTriggers: List<Trigger>
        get() = triggers.map { draft ->
            // Keyboards like to add a space
            when (val trigger = draft.value) {
                is Trigger.Wifi -> trigger.copy(ssid = trigger.ssid.trim())
                is Trigger.Nfc -> trigger.copy(name = trigger.name.trim())
                is Trigger.Sun -> trigger.rounded()
                is Trigger.AppNotification -> trigger.copy(words = trigger.words.trim())
                is Trigger.TextMessage -> trigger.copy(from = trigger.from.trim(), words = trigger.words.trim())
                is Trigger.CalendarEvent -> trigger.copy(words = trigger.words.trim())
                else -> trigger
            }
        }.distinct()

    private val isChanged
        get() = name != automation?.name.orEmpty() ||
            usesActions != initialUsesActions ||
            (if (usesActions) actions != initialActions else script != initialScript) ||
            chosenTriggers != initialTriggers || conditions.cleaned() != initialConditions ||
            inputs.toMap() != initialInputs || putBack != (automation?.putBack ?: false) || secrets.values.any { it.isNotEmpty() }

    /** Whether leaving would lose something. An idea that was opened and left as it is has nothing to lose. */
    // chosenIdea doesn't look at code, so writing code counts as a change
    val hasEdits get() = isChanged && !(newIdea != null && usesActions && chosenIdea == newIdea)

    /** The idea that the form is still exactly. */
    val chosenIdea: Idea?
        get() {
            val triggers = chosenTriggers
            return IDEAS.firstOrNull {
                name == it.name && triggers == listOf(it.trigger) && actions == it.actions && conditions == it.conditions &&
                    putBack == it.putBack
            }
        }

    /** Only while there is nothing to lose: the form is empty, or still exactly an idea. */
    val showsIdeas get() = automation == null && newScript == null && usesActions && (!isChanged || chosenIdea != null)

    /** What is wrong with the settings, by their key. */
    val settingProblems: Map<String, String>
        get() = settings.mapNotNull { setting ->
            val problem = when {
                setting.type != SettingType.SECRET -> setting.problemWithInput(inputs[setting.key].orEmpty())
                // An empty field keeps the saved secret
                secrets[setting.key].isNullOrEmpty() && hasSavedSecret(setting) -> null
                else -> setting.problemWithInput(secrets[setting.key].orEmpty())
            }
            problem?.let { setting.key to it }
        }.toMap()

    fun hasSavedSecret(setting: Setting) = automation?.settingValues?.containsKey(setting.key) == true

    fun use(idea: Idea) {
        name = idea.name
        triggers.clear()
        triggers.add(Draft(idea.trigger, isOpen = idea.trigger.missing != null))
        conditions = idea.conditions
        putBack = idea.putBack
        actionDrafts.clear()
        actionDrafts.addAll(idea.actions.toDrafts())
        showProblems = false
    }

    /** Fills in the idea the user started from. Only once, so that turning the phone keeps what was changed since. */
    fun useNewIdea() {
        if (newIdea != null && !isIdeaUsed) use(newIdea)
        isIdeaUsed = true
    }

    fun switchToCode() {
        if (actions.isNotEmpty()) script = actions.cleaned().toScript()
        else if (script.isBlank()) script = DEFAULT_AUTOMATION_SCRIPT
        usesActions = false
    }

    /** Returns false, and stays with the code, if that would lose code the user wrote. See [replaceCode]. */
    fun switchToActions(): Boolean {
        val isOwnCode = script.isNotBlank() && script != DEFAULT_AUTOMATION_SCRIPT &&
            script != actions.cleaned().toScript()
        if (!isOwnCode) usesActions = true
        return !isOwnCode
    }

    fun replaceCode() {
        usesActions = true
    }

    /**
     * Builds the routine to save, or marks and opens what is wrong. [suggestedName] is used if the name is left
     * empty, which only a routine made of actions can.
     */
    fun save(suggestedName: String?): SaveAttempt {
        val savedName = name.trim().ifEmpty { suggestedName.takeIf { usesActions }.orEmpty() }
        val problems = settingProblems
        val putsBack = putBack && showsPutBack
        // A time without an end can't be put back
        fun isUnfinished(trigger: Trigger) =
            trigger.missing != null || putsBack && trigger is Trigger.DailyTime && trigger.needsUntil
        // In the order of the form
        val firstProblem: Any? = when {
            // With actions, it is only missing if they are too
            savedName.isEmpty() && !usesActions -> NAME_PROBLEM
            problems.isNotEmpty() -> settings.first { it.key in problems }
            triggers.isEmpty() -> TRIGGERS_PROBLEM
            else -> triggers.firstOrNull { isUnfinished(it.value) }
                ?: actionDrafts.firstOrNull { usesActions && it.value.problem(routineIds) != null }
                ?: ACTIONS_PROBLEM.takeIf { usesActions && actions.problem() != null }
        }
        if (firstProblem != null) {
            showProblems = true
            triggers.forEach { if (isUnfinished(it.value)) it.isOpen = true }
            actionDrafts.forEach { if (it.value.problem(routineIds) != null) it.isOpen = true }
            return SaveAttempt.Wrong(firstProblem)
        }
        val values = settings.filter { it.type != SettingType.SECRET }
            .mapNotNull { setting -> setting.valueOf(inputs[setting.key].orEmpty())?.let { setting.key to it } }.toMap()
        val savedActions = if (usesActions) actions.cleaned() else null
        val savedScript = savedActions?.toScript() ?: script
        val savedSecrets = automation?.settingValues.orEmpty().filterKeys { key ->
            settings.any { it.key == key && it.type == SettingType.SECRET }
        }
        val savedTriggers = chosenTriggers.map { it.withEnd(putsBack) }.distinct()
        val saved = (automation ?: Automation(name = savedName, triggers = savedTriggers, script = savedScript)).copy(
            name = savedName,
            triggers = savedTriggers,
            putBack = putsBack,
            conditions = conditions.cleaned(),
            script = savedScript,
            actions = savedActions,
            enabled = isSetup || automation?.enabled ?: true,
            settingValues = values + savedSecrets
        )
        return SaveAttempt.Ready(saved, secrets.filterValues { it.isNotEmpty() })
    }

    /**
     * The part of the form with code that isn't JavaScript, or null. It would keep every action from running.
     * [check] says what is wrong with a script.
     */
    suspend fun findSyntaxProblem(check: suspend (script: String) -> String?): Any? {
        val drafts = actionDrafts.filter { it.value is Action.RunCode }
        if (!usesActions || drafts.isEmpty()) return null
        suspend fun isWrong(actions: List<Action>): Boolean {
            val checked = actions.cleaned().toScript()
            val problem = check(checked) ?: return false
            syntaxProblems[checked] = problem
            return true
        }
        val wrong = drafts.filter { isWrong(listOf(it.value)) }
        wrong.forEach { it.isOpen = true }
        return wrong.firstOrNull() ?: ACTIONS_PROBLEM.takeIf { isWrong(actions) }
    }

    /** Opens what is unfinished before all actions are tried, and returns the first of them. */
    fun openUnfinishedActions(): Draft<Action>? {
        val unfinished = actionDrafts.filter { it.value.problem(routineIds) != null }
        unfinished.forEach { it.isOpen = true }
        return unfinished.firstOrNull()
    }

    companion object {
        /** Keeps the form across rotation and process death. [create] gives the one to restore into. */
        fun saver(create: () -> EditorForm) = Saver<EditorForm, Any>(
            save = { form -> form.saved(this) },
            restore = { saved -> create().apply { restore(saved as List<*>) } }
        )
    }

    private fun saved(scope: SaverScope): Any = with(scope) {
        arrayListOf(
            name,
            script,
            usesActions,
            with(ActionDraftsSaver) { save(actionDrafts) },
            with(TriggerDraftsSaver) { save(triggers) },
            with(ConditionsSaver) { save(conditions) },
            HashMap(inputs),
            showProblems,
            isIdeaUsed,
            putBack
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun restore(saved: List<*>) {
        name = saved[0] as String
        script = saved[1] as String
        usesActions = saved[2] as Boolean
        actionDrafts.clear()
        actionDrafts.addAll(ActionDraftsSaver.restore(saved[3] as Pair<String, BooleanArray>)!!)
        triggers.clear()
        triggers.addAll(TriggerDraftsSaver.restore(saved[4] as Pair<String, BooleanArray>)!!)
        conditions = ConditionsSaver.restore(saved[5] as String)!!
        inputs.clear()
        inputs.putAll(saved[6] as Map<String, String>)
        showProblems = saved[7] as Boolean
        isIdeaUsed = saved[8] as Boolean
        putBack = saved[9] as Boolean
    }
}

/** With the switch off ends aren't saved. With it on, the sun's end is right at the other event unless shifted. */
private fun Trigger.withEnd(isKept: Boolean): Trigger = when (this) {
    is Trigger.DailyTime -> if (isKept) this else copy(until = null)
    is Trigger.Sun -> copy(untilOffset = if (isKept) untilOffset ?: 0 else null)
    else -> this
}

private val TriggerDraftsSaver =
    draftsSaver(encode = AutomationJson::encodeTriggers, decode = AutomationJson::decodeTriggers)
