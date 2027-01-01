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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.IDEAS
import com.gowthamg.automaton.model.Idea
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.cleaned
import com.gowthamg.automaton.model.problem
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.store.AutomationJson
import com.gowthamg.automaton.ui.action.ACTIONS_PROBLEM
import com.gowthamg.automaton.ui.action.ActionDraftsSaver
import com.gowthamg.automaton.ui.action.ActionsEditor
import com.gowthamg.automaton.ui.action.LocalRoutines
import com.gowthamg.automaton.ui.action.OnTry
import com.gowthamg.automaton.ui.action.suggestedName
import com.gowthamg.automaton.ui.action.toDrafts
import com.gowthamg.automaton.ui.code.CodeField
import com.gowthamg.automaton.ui.code.ScriptHelpSheet
import com.gowthamg.automaton.ui.common.AddStepButton
import com.gowthamg.automaton.ui.common.Draft
import com.gowthamg.automaton.ui.common.OutputPanel
import com.gowthamg.automaton.ui.common.ProblemFinder
import com.gowthamg.automaton.ui.common.ProblemText
import com.gowthamg.automaton.ui.common.ScriptSheet
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SectionTitle
import com.gowthamg.automaton.ui.common.draftsSaver
import com.gowthamg.automaton.ui.condition.ConditionsEditor
import com.gowthamg.automaton.ui.condition.ConditionsSaver
import com.gowthamg.automaton.ui.trigger.TriggerEditor
import com.gowthamg.automaton.ui.trigger.TriggerSheet
import com.gowthamg.automaton.ui.trigger.TriggerTile
import com.gowthamg.automaton.ui.trigger.sharingWifiName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val DEFAULT_AUTOMATION_SCRIPT =
    "// atm.context.trigger tells what started the routine\natm.notify.toast(atm.context.trigger.type);"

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
    val settings = automation?.settings.orEmpty()
    val initialTriggers = automation?.triggers.orEmpty()
    val initialInputs = remember {
        settings.filter { it.type != SettingType.SECRET }
            .associate { it.key to it.inputFor(automation?.settingValues?.get(it.key) ?: it.default) }
    }

    var name by rememberSaveable { mutableStateOf(automation?.name.orEmpty()) }
    val initialScript = automation?.script ?: newScript.orEmpty()
    var script by rememberSaveable { mutableStateOf(initialScript) }
    // Someone else's script stays code, so that it also stays restricted
    val canUseActions = automation?.permissions == null
    val initialUsesActions = if (automation == null) newScript == null else automation.actions != null
    val initialActions = automation?.actions.orEmpty()
    var usesActions by rememberSaveable { mutableStateOf(initialUsesActions) }
    val routineIds = LocalRoutines.current.map { it.id }.toSet()
    val actionDrafts = rememberSaveable(saver = ActionDraftsSaver) { initialActions.toDrafts(routineIds) }
    val actions = actionDrafts.map { it.value }
    var showReplaceCode by remember { mutableStateOf(false) }
    val triggers = rememberSaveable(saver = TriggerDraftsSaver) {
        initialTriggers.map { Draft(it, isOpen = it.isUnfinished) }.toMutableStateList()
    }
    val initialConditions = automation?.conditions ?: NO_CONDITIONS
    var conditions by rememberSaveable(stateSaver = ConditionsSaver) { mutableStateOf(initialConditions) }
    val inputs = rememberSaveable(saver = InputsSaver) {
        mutableStateMapOf<String, String>().apply { putAll(initialInputs) }
    }
    // Not saveable: saved state is handed to the system unencrypted
    val secrets = remember { mutableStateMapOf<String, String>() }
    var showProblems by rememberSaveable { mutableStateOf(false) }
    val problemFinder = remember { ProblemFinder() }
    problemFinder.ScrollEffect()
    // By the script they are in, so they are gone once it changes
    val syntaxProblems = remember { mutableStateMapOf<String, String>() }
    var isChecking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var showDiscard by remember { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    val chosenTriggers = triggers.map { draft ->
        // Keyboards like to add a space
        when (val trigger = draft.value) {
            is Trigger.Wifi -> trigger.copy(ssid = trigger.ssid.trim())
            is Trigger.Nfc -> trigger.copy(name = trigger.name.trim())
            is Trigger.Sun -> trigger.rounded()
            is Trigger.AppNotification -> trigger.copy(words = trigger.words.trim())
            is Trigger.CalendarEvent -> trigger.copy(words = trigger.words.trim())
            else -> trigger
        }
    }.distinct()
    val isChanged = name != automation?.name.orEmpty() ||
        usesActions != initialUsesActions ||
        (if (usesActions) actions != initialActions else script != initialScript) ||
        chosenTriggers != initialTriggers || conditions.cleaned() != initialConditions || inputs.toMap() != initialInputs || secrets.values.any { it.isNotEmpty() }

    val problems = settings.mapNotNull { setting ->
        val problem = when {
            setting.type != SettingType.SECRET -> setting.problemWithInput(inputs[setting.key].orEmpty())
            // An empty field keeps the saved secret
            secrets[setting.key].isNullOrEmpty() && automation?.settingValues?.containsKey(setting.key) == true -> null
            else -> setting.problemWithInput(secrets[setting.key].orEmpty())
        }
        problem?.let { setting.key to it }
    }.toMap()

    // With actions, the name can be left out
    val suggestedName = if (usesActions) suggestedName(chosenTriggers, actions) else null

    // Only while there is nothing to lose: the form is empty, or still exactly an idea
    val chosenIdea = IDEAS.firstOrNull {
        name == it.name && chosenTriggers == listOf(it.trigger) && actions == it.actions && conditions == it.conditions
    }
    val showIdeas = automation == null && newScript == null && usesActions && (!isChanged || chosenIdea != null)

    fun use(idea: Idea) {
        name = idea.name
        triggers.clear()
        triggers.add(Draft(idea.trigger, isOpen = idea.trigger.isUnfinished))
        conditions = idea.conditions
        actionDrafts.clear()
        actionDrafts.addAll(idea.actions.toDrafts())
        showProblems = false
    }

    // Once, so that turning the phone keeps what was changed since
    var isIdeaUsed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (newIdea != null && !isIdeaUsed) use(newIdea)
        isIdeaUsed = true
    }
    // An idea that was opened and left as it is has nothing to lose
    // chosenIdea doesn't look at code, so writing code counts as a change
    val hasEdits = isChanged && !(newIdea != null && usesActions && chosenIdea == newIdea)

    /** The part of the form with code that isn't JavaScript, or null. It would keep every action from running. */
    suspend fun findSyntaxProblem(): Any? {
        val drafts = actionDrafts.filter { it.value is Action.RunCode }
        if (!usesActions || drafts.isEmpty()) return null
        suspend fun isWrong(actions: List<Action>): Boolean {
            val checked = actions.cleaned().toScript()
            val problem = syntaxProblem(checked) ?: return false
            syntaxProblems[checked] = problem
            return true
        }
        val wrong = drafts.filter { isWrong(listOf(it.value)) }
        wrong.forEach { it.isOpen = true }
        return wrong.firstOrNull() ?: ACTIONS_PROBLEM.takeIf { isWrong(actionDrafts.map { it.value }) }
    }

    fun save() {
        val savedName = name.trim().ifEmpty { suggestedName.orEmpty() }
        // In the order of the form
        val firstProblem = when {
            // With actions, it is only missing if they are too
            savedName.isEmpty() && !usesActions -> NAME_PROBLEM
            problems.isNotEmpty() -> settings.first { it.key in problems }
            triggers.isEmpty() -> TRIGGERS_PROBLEM
            else -> triggers.firstOrNull { it.value.isUnfinished }
                ?: actionDrafts.firstOrNull { usesActions && it.value.problem(routineIds) != null }
                ?: ACTIONS_PROBLEM.takeIf { usesActions && actions.problem() != null }
        }
        if (firstProblem != null) {
            showProblems = true
            problemFinder.show(firstProblem)
            triggers.forEach { if (it.value.isUnfinished) it.isOpen = true }
            actionDrafts.forEach { if (it.value.problem(routineIds) != null) it.isOpen = true }
            return
        }
        val values = settings.filter { it.type != SettingType.SECRET }
            .mapNotNull { setting -> setting.valueOf(inputs[setting.key].orEmpty())?.let { setting.key to it } }.toMap()
        val savedActions = if (usesActions) actions.cleaned() else null
        val savedScript = savedActions?.toScript() ?: script
        val savedSecrets = automation?.settingValues.orEmpty().filterKeys { key ->
            settings.any { it.key == key && it.type == SettingType.SECRET }
        }
        val saved = (automation ?: Automation(name = savedName, triggers = chosenTriggers, script = savedScript)).copy(
            name = savedName,
            triggers = chosenTriggers,
            conditions = conditions.cleaned(),
            script = savedScript,
            actions = savedActions,
            enabled = isSetup || automation?.enabled ?: true,
            settingValues = values + savedSecrets
        )
        val savedNewSecrets = secrets.filterValues { it.isNotEmpty() }
        isChecking = true
        scope.launch {
            val syntax = try {
                findSyntaxProblem()
            } finally {
                isChecking = false
            }
            if (syntax == null) onSave(saved, savedNewSecrets) else problemFinder.show(syntax)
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
    val canTry = usesActions && automation?.plugin == null

    fun tryAll() {
        val unfinished = actionDrafts.filter { it.value.problem(routineIds) != null }
        unfinished.forEach { it.isOpen = true }
        unfinished.firstOrNull()?.let { problemFinder.show(it) }
        tryProblem = if (unfinished.isEmpty()) actions.problem() else "Fill in every action first"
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

    fun switchToCode() {
        if (actions.isNotEmpty()) script = actions.cleaned().toScript()
        else if (script.isBlank()) script = DEFAULT_AUTOMATION_SCRIPT
        usesActions = false
    }

    fun switchToActions() {
        val isOwnCode = script.isNotBlank() && script != DEFAULT_AUTOMATION_SCRIPT && script != actions.cleaned().toScript()
        if (isOwnCode) showReplaceCode = true else usesActions = true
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
                TextButton(onClick = { showReplaceCode = false; usesActions = true }) { Text("Use actions") }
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
            if (showIdeas) IdeaChips(chosenIdea, onChoose = ::use)

            val nameMissing = showProblems && name.isBlank() && !usesActions
            Box(with(problemFinder) { Modifier.problemAnchor(NAME_PROBLEM) }) {
                NameField(name, suggestedName, onChange = { name = it })
            }
            if (nameMissing) ProblemText("Enter a name")
            else if (name.isBlank() && usesActions) {
                SecondaryText(
                    if (suggestedName == null) "Leave it empty and Automaton picks a name"
                    else "Leave it empty to use this name"
                )
            }

            if (settings.isNotEmpty()) {
                SectionTitle("Settings")
                settings.forEach { setting ->
                    val values = if (setting.type == SettingType.SECRET) secrets else inputs
                    Column(
                        modifier = with(problemFinder) { Modifier.problemAnchor(setting) },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingField(
                            setting = setting,
                            input = values[setting.key].orEmpty(),
                            onInput = { values[setting.key] = it },
                            problem = problems[setting.key].takeIf { showProblems },
                            hasSavedSecret = automation?.settingValues?.containsKey(setting.key) == true
                        )
                    }
                }
            }

            SectionTitle("Runs when")
            triggers.forEach { draft ->
                key(draft) {
                    val sharing = triggers.map { it.value }.sharingWifiName(triggers.indexOf(draft))
                        .map { triggers[it] }
                    TriggerEditor(
                        draft = draft,
                        sharingWifiName = sharing,
                        showProblems = showProblems,
                        missingAccess = missingAccess,
                        onAllow = onAllow,
                        onRemove = { triggers.remove(draft) },
                        modifier = with(problemFinder) { Modifier.problemAnchor(draft) }
                    )
                }
            }
            if (showProblems && triggers.isEmpty()) {
                Box(with(problemFinder) { Modifier.problemAnchor(TRIGGERS_PROBLEM) }) {
                    ProblemText("Add a trigger. Choose Manual if you only want to start it yourself.")
                }
            }
            var isAddingTrigger by remember { mutableStateOf(false) }
            AddStepButton("Add trigger", isEmpty = triggers.isEmpty()) { isAddingTrigger = true }
            if (isAddingTrigger) {
                TriggerSheet(
                    "Add trigger",
                    onChoose = { isAddingTrigger = false; triggers.add(Draft(it, isOpen = true, isNew = true)) },
                    onDismiss = { isAddingTrigger = false }
                )
            }

            SectionTitle("Only if")
            SecondaryText("Optional. Checked when a trigger fires, but not when you start it yourself.")
            ConditionsEditor(
                conditions,
                onChange = { conditions = it },
                isCalendarAllowed = Access.CALENDAR !in missingAccess,
                onAllowCalendar = { onAllow(Access.CALENDAR) }
            )

            if (automation?.plugin == null) {
                FlowRow(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.Bottom,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SectionTitle(if (canUseActions) "Then" else "Script")
                    // Puts the words of the buttons, which are taller, next to the title and at the margin
                    Row(Modifier.offset(12.dp, 12.dp)) {
                        if (!usesActions) TextButton(onClick = { showHelp = true }) { Text("Script help") }
                        if (canUseActions) {
                            TextButton(onClick = { if (usesActions) switchToCode() else switchToActions() }) {
                                Text(if (usesActions) "Write code" else "Use actions")
                            }
                        }
                    }
                }
                if (usesActions) {
                    ActionsEditor(
                        actionDrafts, chosenTriggers, showProblems, syntaxProblems, problemFinder, missingAccess,
                        onAllow, onTry
                    )
                } else {
                    CodeField(script, onCodeChange = { script = it })
                }
            }
        }
    }
}

private const val DONE_MS = 2000L
private const val NAME_PROBLEM = "name"
private const val TRIGGERS_PROBLEM = "triggers"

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

/** It could never fire like this. */
private val Trigger.isUnfinished
    get() = this is Trigger.Nfc && tagId.isEmpty() || this is Trigger.AppNotification && !isChosen ||
        this is Trigger.Sun && !hasLocation

private val TriggerDraftsSaver =
    draftsSaver(encode = AutomationJson::encodeTriggers, decode = AutomationJson::decodeTriggers)

private val InputsSaver = Saver<SnapshotStateMap<String, String>, HashMap<String, String>>(
    save = { HashMap(it) },
    restore = { saved -> mutableStateMapOf<String, String>().apply { putAll(saved) } }
)
