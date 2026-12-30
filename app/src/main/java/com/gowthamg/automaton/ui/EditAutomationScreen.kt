package com.gowthamg.automaton.ui

import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Access
import com.gowthamg.automaton.Action
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.AutomationJson
import com.gowthamg.automaton.BatteryCondition
import com.gowthamg.automaton.IDEAS
import com.gowthamg.automaton.INTERVALS
import com.gowthamg.automaton.Idea
import com.gowthamg.automaton.NO_CONDITIONS
import com.gowthamg.automaton.SettingType
import com.gowthamg.automaton.ScreenState
import com.gowthamg.automaton.PlugType
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.cleaned
import com.gowthamg.automaton.nextIntervalOccurrence
import com.gowthamg.automaton.sharingWifiName
import com.gowthamg.automaton.problem
import com.gowthamg.automaton.toScript
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

const val DEFAULT_AUTOMATION_SCRIPT =
    "// context.event  — trigger name\n// context.data   — trigger payload\ntoast(context.event);"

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
    onBack: () -> Unit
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
        if (isChanged) showDiscard = true else onBack()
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
    BackHandler(enabled = isChanged) { showDiscard = true }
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
                },
                actions = {
                    TextButton(onClick = ::save, enabled = !isChecking) { Text(if (isSetup) "Turn on" else "Save") }
                }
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
            ConditionsEditor(conditions, onChange = { conditions = it })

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

@Composable
private fun TriggerEditor(
    draft: Draft<Trigger>,
    /** Wi-Fi triggers that get the network name entered in this one. */
    sharingWifiName: List<Draft<Trigger>>,
    showProblems: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isChangingType by remember { mutableStateOf(false) }
    val colors = draft.value.colors

    StepCard(
        title = draft.value.typeName,
        sentence = draft.value.sentence(),
        isOpen = draft.isOpen,
        onOpenChange = { draft.isOpen = it },
        menu = listOf(MenuItem("Change trigger") { isChangingType = true }, MenuItem("Remove", onRemove)),
        modifier = modifier,
        isNew = draft.isNew,
        headerColor = colors.container,
        headerContentColor = colors.content,
        tile = { TriggerIcon(draft.value, size = 24.dp) }
    ) {
        when (val trigger = draft.value) {
            is Trigger.Manual ->
                SecondaryText("Tap Run now to start it, or press and hold the Automaton icon, which shows the first four. After saving, you can also add it to Quick Settings or a home screen widget.")
            is Trigger.Share ->
                SecondaryText("In another app, tap Share, then Automaton, then this routine. The script gets the text or link in context.data.")
            is Trigger.NetworkChange ->
                SecondaryText("When the phone changes between Wi-Fi, mobile data and no network.")
            is Trigger.Wifi -> WifiFields(trigger, isShared = sharingWifiName.isNotEmpty()) { changed ->
                if (changed.ssid != trigger.ssid) {
                    sharingWifiName.forEach { it.value = (it.value as Trigger.Wifi).copy(ssid = changed.ssid) }
                }
                draft.value = changed
            }
            is Trigger.DailyTime -> DailyTimeField(trigger) { draft.value = it }
            is Trigger.Interval -> IntervalField(trigger) { draft.value = it }
            is Trigger.Sun -> SunFields(trigger, showProblems) { draft.value = it }
            is Trigger.PhoneStart ->
                SecondaryText("After the phone is turned on or restarted, and you unlock it for the first time.")
            is Trigger.BatteryLevel -> BatteryLevelFields(trigger) { draft.value = it }
            is Trigger.Charger -> ChargerField(trigger) { draft.value = it }
            is Trigger.Screen -> ScreenFields(trigger) { draft.value = it }
            is Trigger.UsbDevice -> {
                ConnectedChips(trigger.connected) { draft.value = Trigger.UsbDevice(it) }
                SecondaryText(
                    "Drives, adapters and other accessories plugged into the phone. " +
                        "Android doesn't report plain keyboards and mice, and a charger or computer isn't one."
                )
            }
            is Trigger.Vpn -> {
                ConnectedChips(trigger.connected) { draft.value = Trigger.Vpn(it) }
                SecondaryText(
                    if (Build.VERSION.SDK_INT >= 31) "Any VPN app counts. Android doesn't say which one it is."
                    else "Any VPN app counts, unless it is set to leave Automaton out."
                )
            }
            is Trigger.Headphones -> {
                ConnectedChips(trigger.connected) { draft.value = Trigger.Headphones(it) }
                SecondaryText("Wired, USB or Bluetooth. Bluetooth speakers and cars count too; to choose one device, use Bluetooth device.")
            }
            is Trigger.Bluetooth -> BluetoothFields(
                trigger,
                isAllowed = Access.BLUETOOTH !in missingAccess,
                onAllow = { onAllow(Access.BLUETOOTH) },
                onChange = { draft.value = it }
            )
            is Trigger.Nfc -> NfcFields(trigger, showProblems) { draft.value = it }
            is Trigger.AppNotification -> NotificationFields(trigger, showProblems) { draft.value = it }
        }
    }

    if (isChangingType) {
        TriggerSheet(
            "Change trigger",
            onChoose = { type ->
                isChangingType = false
                if (type.typeName != draft.value.typeName) draft.value = type
                draft.isOpen = true
            },
            onDismiss = { isChangingType = false }
        )
    }
}

@Composable
private fun DailyTimeField(trigger: Trigger.DailyTime, onChange: (Trigger.DailyTime) -> Unit) {
    TimeButton(trigger.hour, trigger.minute) { hour, minute -> onChange(trigger.copy(hour = hour, minute = minute)) }
    SwitchRow("Exactly on time", trigger.exact) { onChange(trigger.copy(exact = it)) }
    SecondaryText(
        if (trigger.exact) "Android treats it like an alarm clock, so it may show an alarm icon and this time as your next alarm."
        else "To save battery, some phones run it a few minutes late."
    )
}

/** Shows a time, and lets the user pick another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeButton(hour: Int, minute: Int, onChange: (hour: Int, minute: Int) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showPicker = true }) {
        Text(timeOfDay(hour, minute), style = MaterialTheme.typography.titleMedium)
    }
    if (showPicker) {
        val state = rememberTimePickerState(hour, minute)
        AlertDialog(
            onDismissRequest = { showPicker = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = { onChange(state.hour, state.minute); showPicker = false }) {
                    Text("OK")
                }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun IntervalField(trigger: Trigger.Interval, onChange: (Trigger.Interval) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        INTERVALS.forEach { minutes ->
            FilterChip(
                selected = trigger.minutes == minutes,
                onClick  = { onChange(Trigger.Interval(minutes)) },
                label    = {
                    Text(
                        when {
                            minutes < 60 -> "$minutes min"
                            minutes == 60 -> "1 hour"
                            else -> "${minutes / 60} hours"
                        }
                    )
                }
            )
        }
    }
    // Shows that it follows the clock rather than starting from now
    val next = nextIntervalOccurrence(trigger.minutes, System.currentTimeMillis())
    Text(
        "Next run at ${timeOfDay(next)}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun WifiFields(trigger: Trigger.Wifi, isShared: Boolean = false, onChange: (Trigger.Wifi) -> Unit) {
    ConnectedChips(trigger.connected) { onChange(trigger.copy(connected = it)) }
    OutlinedTextField(
        value = trigger.ssid,
        onValueChange = { onChange(trigger.copy(ssid = it)) },
        label = { Text("Network name") },
        placeholder = { Text("Any network") },
        supportingText = {
            val help = if (trigger.ssid.isBlank()) "Leave empty for any Wi-Fi network."
            else "Exactly as in Wi-Fi settings. Android needs location access for this, which you can allow after saving."
            val shared = if (!isShared) ""
            else " Also used when it ${if (trigger.connected) "disconnects" else "connects"}."
            Text(help + shared)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ScreenFields(trigger: Trigger.Screen, onChange: (Trigger.Screen) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ScreenState.ON to "Turns on", ScreenState.OFF to "Turns off", ScreenState.UNLOCKED to "Unlocked")
            .forEach { (state, label) ->
                FilterChip(trigger.state == state, onClick = { onChange(Trigger.Screen(state)) }, label = { Text(label) })
            }
    }
    if (trigger.state == ScreenState.UNLOCKED) {
        SecondaryText("Some phones without a screen lock don't report this.")
    }
    SecondaryText("It isn't started again while an earlier run is still going.")
}

private val PlugType.chipLabel
    get() = when (this) {
        PlugType.ANY -> "Any"
        PlugType.AC -> "Wall charger"
        PlugType.USB -> "USB port"
        PlugType.WIRELESS -> "Wireless"
        PlugType.DOCK -> "Dock"
    }

@Composable
private fun ChargerField(trigger: Trigger.Charger, onChange: (Trigger.Charger) -> Unit) {
    ConnectedChips(trigger.connected) { onChange(trigger.copy(connected = it)) }
    SecondaryText("Power from")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Older versions of Android never report a dock, but a plugin may ask for one
        PlugType.entries
            .filter { it != PlugType.DOCK || Build.VERSION.SDK_INT >= 33 || trigger.source == it }
            .forEach { source ->
                FilterChip(
                    selected = trigger.source == source,
                    onClick = { onChange(trigger.copy(source = source)) },
                    label = { Text(source.chipLabel) }
                )
            }
    }
    when (trigger.source) {
        PlugType.USB -> SecondaryText("A computer, or anything else with a USB port that gives power.")
        PlugType.DOCK -> SecondaryText(
            if (Build.VERSION.SDK_INT >= 33) "Only docks that charge the phone and say they are one."
            else "This phone's version of Android can't tell a dock apart, so this never fires."
        )
        else -> {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BluetoothFields(
    trigger: Trigger.Bluetooth,
    isAllowed: Boolean,
    onAllow: () -> Unit,
    onChange: (Trigger.Bluetooth) -> Unit
) {
    ConnectedChips(trigger.connected) { onChange(trigger.copy(connected = it)) }
    if (!isAllowed) {
        SecondaryText("To notice your devices and let you choose one, Automaton needs access to nearby devices.")
        TextButton(onClick = onAllow) { Text("Allow") }
        return
    }
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    // Read again each time, since one may just have been paired
    val devices = remember(expanded) { context.pairedDevices() }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = trigger.name.ifEmpty { ANY_DEVICE },
            onValueChange = {},
            readOnly = true,
            label = { Text("Device") },
            supportingText = if (devices.isEmpty()) {
                { Text("To choose a device, turn Bluetooth on and pair it with your phone first.") }
            } else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (listOf("" to "") + devices).forEach { (address, name) ->
                DropdownMenuItem(
                    text = { Text(name.ifEmpty { ANY_DEVICE }) },
                    onClick = { expanded = false; onChange(trigger.copy(address = address, name = name)) }
                )
            }
        }
    }
}

private const val ANY_DEVICE = "Any device"

/** Addresses and names, by name. Empty while Bluetooth is off. Needs [Access.BLUETOOTH]. */
private fun Context.pairedDevices(): List<Pair<String, String>> = try {
    getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty().map { device ->
        val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) device.alias else null
        device.address to (alias ?: device.name ?: device.address)
    }.sortedBy { it.second.lowercase() }
} catch (_: SecurityException) {
    emptyList()
}

@Composable
internal fun ConnectedChips(connected: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = connected, onClick = { onChange(true) }, label = { Text("Connected") })
        FilterChip(selected = !connected, onClick = { onChange(false) }, label = { Text("Disconnected") })
    }
}

@Composable
internal fun BatteryLevelFields(trigger: Trigger.BatteryLevel, onChange: (Trigger.BatteryLevel) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = trigger.condition == BatteryCondition.BELOW,
                onClick  = { onChange(trigger.copy(condition = BatteryCondition.BELOW)) },
                label    = { Text("Below") }
            )
            FilterChip(
                selected = trigger.condition == BatteryCondition.ABOVE,
                onClick  = { onChange(trigger.copy(condition = BatteryCondition.ABOVE)) },
                label    = { Text("Above") }
            )
            Text("${trigger.threshold}%", style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value = trigger.threshold.toFloat(),
            onValueChange = { onChange(trigger.copy(threshold = it.roundToInt())) },
            valueRange = 1f..99f,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
