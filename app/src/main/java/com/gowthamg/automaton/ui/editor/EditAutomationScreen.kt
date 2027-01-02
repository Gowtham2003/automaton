package com.gowthamg.automaton.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.IDEAS
import com.gowthamg.automaton.model.Idea
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.problem
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.ui.action.ActionsEditor
import com.gowthamg.automaton.ui.action.LocalPutsBack
import com.gowthamg.automaton.ui.action.LocalRoutines
import com.gowthamg.automaton.ui.action.OnTry
import com.gowthamg.automaton.ui.action.suggestedName
import com.gowthamg.automaton.ui.code.CodeField
import com.gowthamg.automaton.ui.code.ScriptHelpSheet
import com.gowthamg.automaton.ui.common.AddStepButton
import com.gowthamg.automaton.ui.common.Draft
import com.gowthamg.automaton.ui.common.OutputPanel
import com.gowthamg.automaton.ui.common.ProblemFinder
import com.gowthamg.automaton.ui.common.ProblemText
import com.gowthamg.automaton.ui.common.ScriptSheet
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SwitchRow
import com.gowthamg.automaton.ui.common.SectionTitle
import com.gowthamg.automaton.ui.condition.ConditionsEditor
import com.gowthamg.automaton.ui.trigger.TriggerEditor
import com.gowthamg.automaton.ui.trigger.TriggerSheet
import com.gowthamg.automaton.ui.trigger.TriggerTile
import com.gowthamg.automaton.ui.trigger.sharingWifiName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The form for a new automation (null) or an existing one. A new one is made of actions, or of code if
 * there is a [newScript].
 * A plugin's script can't be edited. [isSetup] is for one that was just installed: saving also
 * turns it on. [syntaxProblem] checks the code in actions before saving. [onSave] must also close the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAutomationScreen(
    automation: Automation?,
    newScript: String?,
    isSetup: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onTry: OnTry,
    syntaxProblem: suspend (script: String) -> String?,
    onSave: (Automation, secrets: Map<String, String>) -> Unit,
    onBack: () -> Unit,
    newIdea: Idea? = null
) {
    val routineIds = LocalRoutines.current.map { it.id }.toSet()
    fun newForm() = EditorForm(automation, newScript, isSetup, routineIds, newIdea)
    val form = rememberSaveable(saver = EditorForm.saver(::newForm)) { newForm() }
    form.automation = automation
    form.routineIds = routineIds
    LaunchedEffect(Unit) { form.useNewIdea() }

    var showReplaceCode by remember { mutableStateOf(false) }
    val problemFinder = remember { ProblemFinder() }
    problemFinder.ScrollEffect()
    var isChecking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var showDiscard by remember { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    val actions = form.actions
    val chosenTriggers = form.chosenTriggers
    // With actions, the name can be left out
    val suggestedName = if (form.usesActions) suggestedName(chosenTriggers, actions) else null
    val hasEdits = form.hasEdits

    fun save() {
        when (val attempt = form.save(suggestedName)) {
            is SaveAttempt.Wrong -> problemFinder.show(attempt.problem)
            is SaveAttempt.Ready -> {
                isChecking = true
                scope.launch {
                    val syntax = try {
                        form.findSyntaxProblem(syntaxProblem)
                    } finally {
                        isChecking = false
                    }
                    if (syntax == null) onSave(attempt.automation, attempt.secrets) else problemFinder.show(syntax)
                }
            }
        }
    }

    var isTrying by remember { mutableStateOf(false) }
    // Forgotten when the actions change, and a late result goes with them
    var tryProblem by remember(actions) { mutableStateOf<String?>(null) }
    var output by remember(actions) { mutableStateOf<List<JsBridge.OutputLine>?>(null) }
    var isDone by remember(actions) { mutableStateOf(false) }
    var showOutput by remember(actions) { mutableStateOf(false) }
    LaunchedEffect(isDone) {
        if (isDone) {
            delay(DONE_MS)
            isDone = false
        }
    }
    val canTry = form.usesActions && automation?.plugin == null

    fun tryAll() {
        val unfinished = form.openUnfinishedActions()
        unfinished?.let { problemFinder.show(it) }
        tryProblem = if (unfinished == null) actions.problem() else "Fill in every action first"
        output = null
        if (tryProblem != null) return
        isTrying = true
        // These belong to the actions as they are now
        val showResult: (List<JsBridge.OutputLine>) -> Unit = { lines ->
            output = lines
            isDone = lines.none { it.isError }
        }
        onTry(actions) { isTrying = false; showResult(it) }
    }

    fun leave() {
        if (hasEdits) showDiscard = true else onBack()
    }

    if (showOutput) {
        ScriptSheet("Output", onDismiss = { showOutput = false }) { OutputPanel(output.orEmpty()) }
    }
    if (showHelp) ScriptHelpSheet(onDismiss = { showHelp = false })
    if (showReplaceCode) {
        AlertDialog(
            onDismissRequest = { showReplaceCode = false },
            title = { Text("Replace your code?") },
            text = { Text("Automaton can't turn code into actions. If you switch, saving replaces the code with your actions.") },
            confirmButton = {
                TextButton(onClick = { showReplaceCode = false; form.replaceCode() }) { Text("Use actions") }
            },
            dismissButton = { TextButton(onClick = { showReplaceCode = false }) { Text("Keep code") } }
        )
    }
    BackHandler(enabled = hasEdits) { showDiscard = true }
    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard changes?") },
            confirmButton = { TextButton(onClick = { showDiscard = false; onBack() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("Keep editing") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (automation == null) "New routine" else if (isSetup) "Set up" else "Edit routine")
                },
                navigationIcon = {
                    IconButton(onClick = ::leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            EditorBar(
                saveLabel = if (isSetup) "Turn on" else "Save",
                canSave = !isChecking,
                onSave = ::save,
                tryLabel = if (canTry) tryLabel(actions, isTrying, isDone) else null,
                canTry = !isTrying,
                onTry = ::tryAll,
                notice = if (canTry) tryNotice(actions, tryProblem, output) else null,
                onShow = { showOutput = true }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (form.showsIdeas) IdeaChips(form.chosenIdea, onChoose = form::use)

            val nameMissing = form.showProblems && form.name.isBlank() && !form.usesActions
            Box(with(problemFinder) { Modifier.problemAnchor(NAME_PROBLEM) }) {
                NameField(form.name, suggestedName, onChange = { form.name = it })
            }
            if (nameMissing) ProblemText("Enter a name")
            else if (form.name.isBlank() && form.usesActions) {
                SecondaryText(
                    if (suggestedName == null) "Leave it empty and Automaton picks a name"
                    else "Leave it empty to use this name"
                )
            }

            val settings = automation?.settings.orEmpty()
            val problems = form.settingProblems
            if (settings.isNotEmpty()) {
                SectionTitle("Settings")
                settings.forEach { setting ->
                    val values = if (setting.type == SettingType.SECRET) form.secrets else form.inputs
                    Column(
                        modifier = with(problemFinder) { Modifier.problemAnchor(setting) },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingField(
                            setting = setting,
                            input = values[setting.key].orEmpty(),
                            onInput = { values[setting.key] = it },
                            problem = problems[setting.key].takeIf { form.showProblems },
                            hasSavedSecret = form.hasSavedSecret(setting)
                        )
                    }
                }
            }

            SectionTitle("Runs when")
            form.triggers.forEach { draft ->
                key(draft) {
                    val sharing = form.triggers.map { it.value }.sharingWifiName(form.triggers.indexOf(draft))
                        .map { form.triggers[it] }
                    TriggerEditor(
                        draft = draft,
                        sharingWifiName = sharing,
                        showProblems = form.showProblems,
                        putBack = form.putBack && form.showsPutBack,
                        missingAccess = missingAccess,
                        onAllow = onAllow,
                        onRemove = { form.triggers.remove(draft) },
                        modifier = with(problemFinder) { Modifier.problemAnchor(draft) }
                    )
                }
            }
            if (form.showProblems && form.triggers.isEmpty()) {
                Box(with(problemFinder) { Modifier.problemAnchor(TRIGGERS_PROBLEM) }) {
                    ProblemText("Add a trigger. Choose Manual if you only want to start it yourself.")
                }
            }
            var isAddingTrigger by remember { mutableStateOf(false) }
            AddStepButton("Add trigger", isEmpty = form.triggers.isEmpty()) { isAddingTrigger = true }
            if (isAddingTrigger) {
                TriggerSheet(
                    "Add trigger",
                    onChoose = { isAddingTrigger = false; form.triggers.add(Draft(it, isOpen = true, isNew = true)) },
                    onDismiss = { isAddingTrigger = false }
                )
            }

            SectionTitle("Only if")
            SecondaryText("Optional. Checked when a trigger fires, but not when you start it yourself.")
            ConditionsEditor(
                form.conditions,
                onChange = { form.conditions = it },
                isCalendarAllowed = Access.CALENDAR !in missingAccess,
                onAllowCalendar = { onAllow(Access.CALENDAR) }
            )

            if (automation?.plugin == null) {
                FlowRow(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.Bottom,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SectionTitle(if (form.canUseActions) "Then" else "Script")
                    // Puts the words of the buttons, which are taller, next to the title and at the margin
                    Row(Modifier.offset(12.dp, 12.dp)) {
                        if (!form.usesActions) TextButton(onClick = { showHelp = true }) { Text("Script help") }
                        if (form.canUseActions) {
                            TextButton(onClick = {
                                if (form.usesActions) form.switchToCode()
                                else if (!form.switchToActions()) showReplaceCode = true
                            }) {
                                Text(if (form.usesActions) "Write code" else "Use actions")
                            }
                        }
                    }
                }
                if (form.usesActions) {
                    CompositionLocalProvider(LocalPutsBack provides (form.putBack && form.showsPutBack)) {
                        ActionsEditor(
                            form.actionDrafts, chosenTriggers, form.showProblems, form.syntaxProblems, problemFinder,
                            missingAccess,
                            onAllow, onTry
                        )
                    }
                } else {
                    CodeField(form.script, onCodeChange = { form.script = it })
                }
            }
            // Also for a plugin's routine, which has no actions here
            if (form.showsPutBack) {
                Column {
                    SwitchRow("Put it back when it ends", form.putBack) { form.putBack = it }
                    SecondaryText(
                        "Sound, volume, Do Not Disturb, brightness, screen timeout and torch return to how they were."
                    )
                }
            }
        }
    }
}

private const val DONE_MS = 2000L

@Composable
private fun IdeaChips(chosen: Idea?, onChoose: (Idea) -> Unit) {
    SecondaryText("Start from an idea and change what you like, or fill in your own.")
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        IDEAS.forEach { idea ->
            FilterChip(
                selected = idea == chosen,
                onClick = { onChoose(idea) },
                label = { Text(idea.name) },
                leadingIcon = { TriggerTile(idea.trigger, size = 24.dp) }
            )
        }
    }
}

/** The routine's name in the size it has on its own page. Shows the [suggested] one while it is empty. */
@Composable
private fun NameField(name: String, suggested: String?, onChange: (String) -> Unit) {
    val style = MaterialTheme.typography.headlineMedium
    BasicTextField(
        value = name,
        // It can take several lines, but only by wrapping
        onValueChange = { onChange(it.replace("\n", "")) },
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Name" },
        decorationBox = { field ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (name.isEmpty()) {
                        Text(suggested ?: "Name", style = style, color = MaterialTheme.colorScheme.outline)
                    }
                    field()
                }
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    )
}
