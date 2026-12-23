package com.gowthamg.automaton.ui

import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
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
import com.gowthamg.automaton.TRIGGER_TYPES
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.cleaned
import com.gowthamg.automaton.nextIntervalOccurrence
import com.gowthamg.automaton.problem
import com.gowthamg.automaton.toScript
import kotlin.math.roundToInt

const val DEFAULT_AUTOMATION_SCRIPT =
    "// context.event  — trigger name\n// context.data   — trigger payload\ntoast(context.event);"

/**
 * The form for a new automation (null) or an existing one. A new one is made of actions, or of code if
 * there is a [newScript].
 * A plugin's script can't be edited. [isSetup] is for one that was just installed: saving also
 * turns it on. [onSave] must also close the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAutomationScreen(
    automation: Automation?,
    newScript: String?,
    isSetup: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onTry: (Action, onDone: (problem: String?) -> Unit) -> Unit,
    onSave: (Automation, secrets: Map<String, String>) -> Unit,
    onBack: () -> Unit
) {
    val settings = automation?.settings.orEmpty()
    val initialTriggers = remember { automation?.triggers ?: listOf(Trigger.NetworkChange) }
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
    var actions by rememberSaveable(stateSaver = ActionsSaver) { mutableStateOf(initialActions) }
    var showReplaceCode by remember { mutableStateOf(false) }
    val triggers = rememberSaveable(saver = TriggerDraftsSaver) {
        initialTriggers.map { TriggerDraft(it) }.toMutableStateList()
    }
    val initialConditions = automation?.conditions ?: NO_CONDITIONS
    var conditions by rememberSaveable(stateSaver = ConditionsSaver) { mutableStateOf(initialConditions) }
    val inputs = rememberSaveable(saver = InputsSaver) {
        mutableStateMapOf<String, String>().apply { putAll(initialInputs) }
    }
    // Not saveable: saved state is handed to the system unencrypted
    val secrets = remember { mutableStateMapOf<String, String>() }
    var showProblems by rememberSaveable { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    val chosenTriggers = triggers.map { draft ->
        // Keyboards like to add a space
        when (val trigger = draft.trigger) {
            is Trigger.Wifi -> trigger.copy(ssid = trigger.ssid.trim())
            is Trigger.Nfc -> trigger.copy(name = trigger.name.trim())
            is Trigger.AppNotification -> trigger.copy(words = trigger.words.trim())
            else -> trigger
        }
    }.distinct()
    val isUnfinished = chosenTriggers.any {
        it is Trigger.Nfc && it.tagId.isEmpty() || it is Trigger.AppNotification && !it.isChosen
    }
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
        triggers.add(TriggerDraft(idea.trigger))
        conditions = idea.conditions
        actions = idea.actions
        showProblems = false
    }

    fun save() {
        val savedName = name.trim().ifEmpty { suggestedName.orEmpty() }
        val actionsUnfinished = usesActions && (actions.problem() != null || actions.any { it.problem() != null })
        if (savedName.isEmpty() || isUnfinished || actionsUnfinished || problems.isNotEmpty()) {
            showProblems = true
            return
        }
        val values = settings.filter { it.type != SettingType.SECRET }
            .mapNotNull { setting -> setting.valueOf(inputs[setting.key].orEmpty())?.let { setting.key to it } }.toMap()
        val savedActions = if (usesActions) actions.cleaned() else null
        val savedScript = savedActions?.toScript() ?: script
        val savedSecrets = automation?.settingValues.orEmpty().filterKeys { key ->
            settings.any { it.key == key && it.type == SettingType.SECRET }
        }
        onSave(
            (automation ?: Automation(name = savedName, triggers = chosenTriggers, script = savedScript)).copy(
                name = savedName,
                triggers = chosenTriggers,
                conditions = conditions.cleaned(),
                script = savedScript,
                actions = savedActions,
                enabled = isSetup || automation?.enabled ?: true,
                settingValues = values + savedSecrets
            ),
            secrets.filterValues { it.isNotEmpty() }
        )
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
                actions = { TextButton(onClick = ::save) { Text(if (isSetup) "Turn on" else "Save") } }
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
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                isError = nameMissing,
                supportingText = when {
                    nameMissing -> ({ Text("Must be filled in") })
                    name.isBlank() && usesActions -> ({
                        Text(
                            if (suggestedName == null) "Leave it empty and Automaton picks a name"
                            else "Leave it empty for “$suggestedName”"
                        )
                    })
                    else -> null
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (settings.isNotEmpty()) {
                SectionTitle("Settings")
                settings.forEach { setting ->
                    val values = if (setting.type == SettingType.SECRET) secrets else inputs
                    SettingField(
                        setting = setting,
                        input = values[setting.key].orEmpty(),
                        onInput = { values[setting.key] = it },
                        problem = problems[setting.key].takeIf { showProblems },
                        hasSavedSecret = automation?.settingValues?.containsKey(setting.key) == true
                    )
                }
            }

            SectionTitle("Runs when")
            triggers.forEach { draft ->
                key(draft) {
                    TriggerEditor(
                        draft = draft,
                        showProblems = showProblems,
                        missingAccess = missingAccess,
                        onAllow = onAllow,
                        onRemove = if (triggers.size > 1) ({ triggers.remove(draft) }) else null
                    )
                }
            }
            TextButton(onClick = { triggers.add(TriggerDraft(Trigger.DailyTime(8, 0))) }) { Text("Add trigger") }

            SectionTitle("Only if")
            SecondaryText("Optional. Checked when a trigger fires, but not when you start it yourself.")
            ConditionsEditor(conditions, onChange = { conditions = it })

            if (automation?.plugin == null) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SectionTitle(if (canUseActions) "Then" else "Script")
                    if (!usesActions) TextButton(onClick = { showHelp = true }) { Text("Script help") }
                }
                if (canUseActions) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = usesActions,
                            onClick = { if (!usesActions) switchToActions() },
                            label = { Text("Choose actions") }
                        )
                        FilterChip(
                            selected = !usesActions,
                            onClick = { if (usesActions) switchToCode() },
                            label = { Text("Write code") }
                        )
                    }
                }
                if (usesActions) {
                    ActionsEditor(
                        actions, chosenTriggers, showProblems, missingAccess, onAllow, onTry, onChange = { actions = it }
                    )
                } else {
                    OutlinedTextField(
                        value = script,
                        onValueChange = { script = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            }
        }
    }
}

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

/** A trigger being edited. */
private class TriggerDraft(initial: Trigger) {
    var trigger by mutableStateOf(initial)
}

private val TriggerDraftsSaver = Saver<SnapshotStateList<TriggerDraft>, String>(
    save = { drafts -> AutomationJson.encodeTriggers(drafts.map { it.trigger }) },
    restore = { json -> AutomationJson.decodeTriggers(json).map { TriggerDraft(it) }.toMutableStateList() }
)

private val InputsSaver = Saver<SnapshotStateMap<String, String>, HashMap<String, String>>(
    save = { HashMap(it) },
    restore = { saved -> mutableStateMapOf<String, String>().apply { putAll(saved) } }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TriggerEditor(
    draft: TriggerDraft,
    showProblems: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onRemove: (() -> Unit)?
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TriggerTile(draft.trigger)
                ExposedDropdownMenuBox(
                    expanded = menuExpanded,
                    onExpandedChange = { menuExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = draft.trigger.typeName,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        TRIGGER_TYPES.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.typeName) },
                                onClick = {
                                    if (type.typeName != draft.trigger.typeName) draft.trigger = type
                                    menuExpanded = false
                                }
                            )
                        }
                    }
                }
                if (onRemove != null) {
                    IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Remove trigger") }
                }
            }

            when (val trigger = draft.trigger) {
                is Trigger.Manual ->
                    SecondaryText("Tap Run now to start it, or press and hold the Automaton icon, which shows the first four. After saving, you can also add it to Quick Settings or a home screen widget.")
                is Trigger.Share ->
                    SecondaryText("In another app, tap Share, then Automaton, then this routine. The script gets the text or link in context.data.")
                is Trigger.NetworkChange -> {}
                is Trigger.Wifi -> WifiFields(trigger) { draft.trigger = it }
                is Trigger.DailyTime -> DailyTimeField(trigger) { draft.trigger = it }
                is Trigger.Interval -> IntervalField(trigger) { draft.trigger = it }
                is Trigger.PhoneStart ->
                    SecondaryText("After the phone is turned on or restarted, and you unlock it for the first time.")
                is Trigger.BatteryLevel -> BatteryLevelFields(trigger) { draft.trigger = it }
                is Trigger.Charger -> ChargerField(trigger) { draft.trigger = it }
                is Trigger.Headphones -> {
                    ConnectedChips(trigger.connected) { draft.trigger = Trigger.Headphones(it) }
                    SecondaryText("Wired, USB or Bluetooth. Bluetooth speakers and cars count too; to choose one device, use Bluetooth device.")
                }
                is Trigger.Bluetooth -> BluetoothFields(
                    trigger,
                    isAllowed = Access.BLUETOOTH !in missingAccess,
                    onAllow = { onAllow(Access.BLUETOOTH) },
                    onChange = { draft.trigger = it }
                )
                is Trigger.Nfc -> NfcFields(trigger, showProblems) { draft.trigger = it }
                is Trigger.AppNotification -> NotificationFields(trigger, showProblems) { draft.trigger = it }
            }
        }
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
internal fun WifiFields(trigger: Trigger.Wifi, onChange: (Trigger.Wifi) -> Unit) {
    ConnectedChips(trigger.connected) { onChange(trigger.copy(connected = it)) }
    OutlinedTextField(
        value = trigger.ssid,
        onValueChange = { onChange(trigger.copy(ssid = it)) },
        label = { Text("Network name") },
        placeholder = { Text("Any network") },
        supportingText = {
            Text(
                if (trigger.ssid.isBlank()) "Leave empty for any Wi-Fi network"
                else "Exactly as in Wi-Fi settings. Android needs location access for this, which you can allow after saving."
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ChargerField(trigger: Trigger.Charger, onChange: (Trigger.Charger) -> Unit) {
    ConnectedChips(trigger.connected) { onChange(Trigger.Charger(it)) }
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
