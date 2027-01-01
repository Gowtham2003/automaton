package com.gowthamg.automaton.ui.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.ActionJson
import com.gowthamg.automaton.model.Placeholder
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.cleaned
import com.gowthamg.automaton.model.problem
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.script.calls
import com.gowthamg.automaton.script.functionsNeeding
import com.gowthamg.automaton.ui.common.AddStepButton
import com.gowthamg.automaton.ui.common.Draft
import com.gowthamg.automaton.ui.common.MenuItem
import com.gowthamg.automaton.ui.common.OutputPanel
import com.gowthamg.automaton.ui.common.ProblemFinder
import com.gowthamg.automaton.ui.common.ProblemText
import com.gowthamg.automaton.ui.common.STEP_HEADER_HEIGHT
import com.gowthamg.automaton.ui.common.STEP_TILE_SIZE
import com.gowthamg.automaton.ui.common.ScriptSheet
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SectionTitle
import com.gowthamg.automaton.ui.common.StepCard
import com.gowthamg.automaton.ui.common.TypeRow
import com.gowthamg.automaton.ui.common.draftsSaver
import com.gowthamg.automaton.ui.common.hint
import com.gowthamg.automaton.ui.common.rememberReorderState
import com.gowthamg.automaton.ui.common.stepLine
import org.json.JSONArray

internal val ActionDraftsSaver =
    draftsSaver<Action>(encode = { ActionJson.encode(it).toString() }, decode = { ActionJson.decode(JSONArray(it)) })

/** Closed, unless there is something left to fill in. */
internal fun List<Action>.toDrafts(routines: Set<String>? = null) =
    map { Draft(it, isOpen = it.problem(routines) != null) }.toMutableStateList()

/**
 * [triggers] decide which values can be put into texts. [onTry] does actions now and reports what they printed.
 * [syntaxProblems] are the mistakes found in code when saving, by the script of the action or of the whole list.
 * [problemFinder] finds an unfinished action by its draft, and a problem with the whole list by [ACTIONS_PROBLEM].
 */
@Composable
internal fun ActionsEditor(
    drafts: SnapshotStateList<Draft<Action>>,
    triggers: List<Trigger>,
    showProblems: Boolean,
    syntaxProblems: Map<String, String>,
    problemFinder: ProblemFinder,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onTry: OnTry
) {
    var isAdding by remember { mutableStateOf(false) }
    val reorder = rememberReorderState(drafts)
    val placeholders = Placeholder.offeredFor(triggers)

    if (drafts.isEmpty()) SecondaryText("Choose what Automaton should do. Actions run from top to bottom.")
    Column {
        drafts.forEachIndexed { index, draft ->
            key(draft) {
                val menu = buildList {
                    if (index > 0) add(MenuItem("Move up") { drafts.add(index - 1, drafts.removeAt(index)) })
                    if (index < drafts.lastIndex) add(MenuItem("Move down") { drafts.add(index + 1, drafts.removeAt(index)) })
                    add(MenuItem("Remove") { drafts.remove(draft) })
                }
                Row(
                    modifier = with(reorder) { Modifier.reorderRow(draft) }
                        .stepLine(index == 0, index == drafts.lastIndex, STEP_HEADER_HEIGHT / 2)
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.padding(top = (STEP_HEADER_HEIGHT - STEP_TILE_SIZE) / 2)) { ActionTile(draft.value) }
                    ActionCard(
                        draft, menu, placeholders, showProblems, syntaxProblems, missingAccess, onAllow, onTry,
                        modifier = with(problemFinder) { Modifier.weight(1f).problemAnchor(draft) },
                        handle = if (drafts.size > 1) with(reorder) { Modifier.reorderHandle(draft) } else null
                    )
                }
            }
        }
    }
    val actions = drafts.map { it.value }
    // Such as the same name used twice. With one action, its card says it.
    val clash = syntaxProblems[actions.cleaned().toScript()]?.takeIf { actions.size > 1 }
    val listProblem = actions.problem().takeIf { showProblems } ?: clash?.let { "These actions don't work together: $it" }
    listProblem?.let {
        Box(with(problemFinder) { Modifier.problemAnchor(ACTIONS_PROBLEM) }) { ProblemText(it) }
    }
    AddStepButton("Add action", isEmpty = drafts.isEmpty()) { isAdding = true }

    if (isAdding) {
        ScriptSheet("Add action", onDismiss = { isAdding = false }) {
            ACTION_GROUPS.forEach { (title, types) ->
                Column {
                    SectionTitle(title)
                    types.forEach { type ->
                        TypeRow(
                            type.name, type.description,
                            onClick = { isAdding = false; drafts.add(Draft(type.action, isOpen = true, isNew = true)) }
                        ) { ActionTile(type.action, size = 40.dp) }
                    }
                }
            }
        }
    }
}

internal const val ACTIONS_PROBLEM = "actions"

internal typealias OnTry = (List<Action>, onDone: (List<JsBridge.OutputLine>) -> Unit) -> Unit

/** Only the user's own code prints something worth reading, so for others this is only what went wrong. */
@Composable
private fun TryResult(actions: List<Action>, output: List<JsBridge.OutputLine>) {
    if (actions.any { it is Action.RunCode }) OutputPanel(output)
    else output.firstOrNull { it.isError }?.let { ProblemText(it.text) }
}

@Composable
private fun ActionCard(
    draft: Draft<Action>,
    menu: List<MenuItem>,
    placeholders: List<Placeholder>,
    showProblem: Boolean,
    syntaxProblems: Map<String, String>,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onTry: OnTry,
    modifier: Modifier = Modifier,
    handle: Modifier? = null
) {
    val action = draft.value
    var isTrying by remember { mutableStateOf(false) }
    // Forgotten when the action changes
    var tryProblem by remember(action) { mutableStateOf<String?>(null) }
    var output by remember(action) { mutableStateOf<List<JsBridge.OutputLine>?>(null) }

    val unfinished = action.problem(LocalRoutines.current.map { it.id }.toSet())
    val syntaxProblem = if (action is Action.RunCode) syntaxProblems[listOf(action).toScript()] else null
    val problem = tryProblem ?: unfinished.takeIf { showProblem } ?: syntaxProblem?.let { "Mistake in the code: $it" }
    val silences = action is Action.SetSound || action is Action.DoNotDisturb ||
        action is Action.RunCode && action.code.calls(*functionsNeeding(Access.DO_NOT_DISTURB))
    val changesScreen = action is Action.SetBrightness || action is Action.SetScreenTimeout ||
        action is Action.RunCode && action.code.calls(*functionsNeeding(Access.SYSTEM_SETTINGS))
    val needed = listOfNotNull(
        Access.DO_NOT_DISTURB.takeIf { silences && it in missingAccess },
        Access.SYSTEM_SETTINGS.takeIf { changesScreen && it in missingAccess }
    )
    // A closed one stays short, unless something went wrong
    val shownOutput = output?.takeIf { lines -> draft.isOpen || lines.any { it.isError } }
    // Without its fields, a closed one has to say that something is left to fill in
    val hint = unfinished.takeIf { problem == null && !draft.isOpen }

    StepCard(
        title = action.typeName,
        // A deleted routine is worth saying in the sentence
        sentence = if (unfinished == null || action is Action.RunRoutine) action.sentence() else action.typeName,
        isOpen = draft.isOpen,
        onOpenChange = { draft.isOpen = it },
        menu = menu,
        modifier = modifier,
        isNew = draft.isNew,
        handle = handle,
        notice = if (problem == null && hint == null && shownOutput == null && needed.isEmpty()) null else ({
            needed.forEach { access ->
                SecondaryText(
                    if (access == Access.DO_NOT_DISTURB) {
                        "Automaton needs Do Not Disturb access for this. Choose Automaton in the list that opens."
                    } else {
                        "Automaton needs permission to modify system settings for this."
                    }
                )
                TextButton(onClick = { onAllow(access) }) { Text("Allow") }
            }
            hint?.let { SecondaryText(it) }
            problem?.let { ProblemText(it) }
            shownOutput?.let { TryResult(listOf(action), it) }
        }),
        openActions = {
            // The others show nothing here
            if (action !is Action.Wait && action !is Action.ShowOnWidget) {
                TextButton(
                    onClick = {
                        tryProblem = unfinished
                        if (unfinished == null) {
                            isTrying = true
                            onTry(listOf(action)) { isTrying = false; output = it }
                        }
                    },
                    enabled = !isTrying
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Try", Modifier.padding(start = 8.dp))
                }
            }
        }
    ) {
        ActionFields(action, placeholders) { draft.value = it }
    }
}
