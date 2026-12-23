package com.gowthamg.automaton.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Access
import com.gowthamg.automaton.Action
import com.gowthamg.automaton.ActionJson
import com.gowthamg.automaton.Placeholder
import com.gowthamg.automaton.SoundMode
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.VolumeType
import com.gowthamg.automaton.WAITS
import com.gowthamg.automaton.problem
import org.json.JSONArray
import kotlin.math.roundToInt

private class ActionType(val name: String, val description: String, val action: Action)

/** One of each kind that can be added, as the user sees them. */
private val ACTION_GROUPS = listOf(
    "Tell or ask you" to listOf(
        ActionType("Show a notification", "With your own text", Action.Notify("", "")),
        ActionType("Ring an alarm", "Rings until you stop it, even in silent mode", Action.Alarm("", "")),
        ActionType("Say something", "Reads a text aloud", Action.Speak("")),
        ActionType("Ask me first", "Only goes on if you tap Yes", Action.Ask("")),
        ActionType("Show on the widget", "A short text on your home screen", Action.ShowOnWidget(""))
    ),
    "Change the phone" to listOf(
        ActionType("Silence the phone", "Or set it to vibrate, or turn the sound on", Action.SetSound(SoundMode.SILENT)),
        ActionType("Do Not Disturb", "Turn it on or off", Action.DoNotDisturb(true)),
        ActionType("Set the volume", "Of media, ringing, notifications or alarms", Action.SetVolume(VolumeType.MEDIA, 50)),
        ActionType("Torch", "Turn it on or off", Action.Torch(true)),
        ActionType("Vibrate", "Once, for half a second", Action.Vibrate)
    ),
    "Open or copy" to listOf(
        ActionType("Open an app", "Any app on this phone", Action.OpenApp("")),
        ActionType("Open a link", "In the browser or the app it belongs to", Action.OpenLink("")),
        ActionType("Copy text", "Ready to paste in any app", Action.CopyText(""))
    ),
    "Timing" to listOf(
        ActionType("Wait", "Before the next action", Action.Wait(10))
    )
)

private val Action.typeName: String
    get() = ACTION_GROUPS.firstNotNullOf { (_, types) -> types.firstOrNull { it.action::class == this::class } }.name

internal val ActionsSaver = Saver<List<Action>, String>(
    save = { ActionJson.encode(it).toString() },
    restore = { ActionJson.decode(JSONArray(it)) }
)

private val Action.icon: ImageVector
    get() = when (this) {
        is Action.Notify -> Icons.Filled.Notifications
        is Action.Alarm -> AutomatonIcons.Alarm
        is Action.Speak -> AutomatonIcons.Speech
        is Action.Ask -> AutomatonIcons.Question
        is Action.ShowOnWidget -> AutomatonIcons.Widget
        is Action.SetSound -> when (mode) {
            SoundMode.SILENT -> AutomatonIcons.VolumeOff
            SoundMode.VIBRATE -> AutomatonIcons.Vibrate
            SoundMode.NORMAL -> AutomatonIcons.Volume
        }
        is Action.DoNotDisturb -> AutomatonIcons.DoNotDisturb
        is Action.SetVolume -> AutomatonIcons.Volume
        is Action.Torch -> AutomatonIcons.Torch
        is Action.Vibrate -> AutomatonIcons.Vibrate
        is Action.OpenApp -> AutomatonIcons.Open
        is Action.OpenLink -> AutomatonIcons.Link
        is Action.CopyText -> AutomatonIcons.Copy
        is Action.Wait -> AutomatonIcons.Hourglass
    }

/** All actions look the same, since colours tell triggers apart. */
@Composable
private fun ActionTile(action: Action, size: Dp = STEP_TILE_SIZE) = NeutralTile(action.icon, size)

@Composable
internal fun NeutralTile(icon: ImageVector, size: Dp = STEP_TILE_SIZE) {
    Box(
        modifier = Modifier
            .size(size)
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(size / 3)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size / 2)
        )
    }
}

/** For example "Set the media volume to 50%". */
@Composable
private fun Action.sentence(): String = when (this) {
    is Action.Notify -> "Show the notification “$title”"
    is Action.Alarm -> "Ring the alarm “$title”"
    is Action.Speak -> "Say “$text”"
    is Action.Ask -> "Ask “$question” and only go on after Yes"
    is Action.ShowOnWidget -> if (text.isEmpty()) "Clear the text on the widget" else "Show “$text” on the widget"
    is Action.SetSound -> when (mode) {
        SoundMode.SILENT -> "Silence the phone"
        SoundMode.VIBRATE -> "Set the phone to vibrate"
        SoundMode.NORMAL -> "Turn the phone's sound on"
    }
    is Action.DoNotDisturb -> "Turn Do Not Disturb ${if (on) "on" else "off"}"
    is Action.SetVolume -> "Set the ${type.label.lowercase()} volume to $percent%"
    is Action.Torch -> "Turn the torch ${if (on) "on" else "off"}"
    is Action.Vibrate -> "Vibrate"
    is Action.OpenApp -> "Open ${appName(app)}"
    is Action.OpenLink -> "Open $url"
    is Action.CopyText -> "Copy “$text”"
    is Action.Wait -> "Wait ${duration(seconds)}"
}

private val VolumeType.label
    get() = when (this) {
        VolumeType.MEDIA -> "Media"
        VolumeType.RING -> "Ring"
        VolumeType.NOTIFICATION -> "Notification"
        VolumeType.ALARM -> "Alarm"
    }

private fun duration(seconds: Int) = when {
    seconds == 60 -> "1 minute"
    seconds % 60 == 0 -> "${seconds / 60} minutes"
    else -> "$seconds seconds"
}

/** For example "Silence the phone when the charger is connected", or null without any actions. */
@Composable
internal fun suggestedName(triggers: List<Trigger>, actions: List<Action>): String? {
    val main = actions.firstOrNull { it !is Action.Ask && it !is Action.Wait } ?: actions.firstOrNull() ?: return null
    val what = when (main) {
        is Action.SetSound, is Action.DoNotDisturb, is Action.SetVolume, is Action.Torch, is Action.Vibrate -> main.sentence()
        is Action.OpenApp -> if (main.app.isEmpty()) main.typeName else main.sentence()
        // The user's own text could be long
        else -> main.typeName
    }
    val trigger = triggers.firstOrNull { it !is Trigger.Manual } ?: return what
    if (trigger is Trigger.DailyTime) return "$what at ${timeOfDay(trigger.hour, trigger.minute)}"
    return "$what ${trigger.sentence().replaceFirstChar { it.lowercase() }}"
}

@Composable
internal fun List<Action>.steps(): List<Step> = map { action -> Step(action.sentence()) { ActionTile(action) } }

/** For a script written as code: what it does can only be told in its author's words. */
internal fun scriptStep(description: String) =
    Step(description.ifEmpty { "Run its script" }) { NeutralTile(AutomatonIcons.Code) }

@Composable
internal fun ActionRows(actions: List<Action>) {
    actions.forEach { action ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionTile(action)
            Text(action.sentence())
        }
    }
}

/** [triggers] decide which values can be put into texts. [onTry] does one action now and reports what went wrong. */
@Composable
internal fun ActionsEditor(
    actions: List<Action>,
    triggers: List<Trigger>,
    showProblems: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onTry: (Action, onDone: (problem: String?) -> Unit) -> Unit,
    onChange: (List<Action>) -> Unit
) {
    var isAdding by remember { mutableStateOf(false) }
    val placeholders = Placeholder.offeredFor(triggers)

    if (actions.isEmpty()) SecondaryText("Choose what Automaton should do. Actions run from top to bottom.")
    actions.forEachIndexed { index, action ->
        ActionCard(
            action = action,
            placeholders = placeholders,
            showProblem = showProblems,
            missingAccess = missingAccess,
            onAllow = onAllow,
            onTry = onTry,
            onChange = { changed -> onChange(actions.toMutableList().apply { set(index, changed) }) },
            // Enough to put them in any order
            onMoveUp = if (index == 0) null else {
                { onChange(actions.toMutableList().apply { add(index - 1, removeAt(index)) }) }
            },
            onRemove = { onChange(actions.filterIndexed { i, _ -> i != index }) }
        )
    }
    if (showProblems) actions.problem()?.let { ProblemText(it) }
    TextButton(onClick = { isAdding = true }) { Text("Add action") }

    if (isAdding) {
        ScriptSheet("Add action", onDismiss = { isAdding = false }) {
            ACTION_GROUPS.forEach { (title, types) ->
                Column {
                    SectionTitle(title)
                    types.forEach { type ->
                        ActionTypeRow(type) { isAdding = false; onChange(actions + type.action) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionTypeRow(type: ActionType, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ActionTile(type.action, size = 40.dp)
        Column {
            Text(type.name, style = MaterialTheme.typography.bodyLarge)
            SecondaryText(type.description)
        }
    }
}

@Composable
private fun ActionCard(
    action: Action,
    placeholders: List<Placeholder>,
    showProblem: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onTry: (Action, onDone: (problem: String?) -> Unit) -> Unit,
    onChange: (Action) -> Unit,
    onMoveUp: (() -> Unit)?,
    onRemove: () -> Unit
) {
    var isTrying by remember { mutableStateOf(false) }
    // Forgotten when the action changes
    var tryProblem by remember(action) { mutableStateOf<String?>(null) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionTile(action)
                Text(
                    action.typeName,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                )
                // The others show nothing here
                if (action !is Action.Wait && action !is Action.ShowOnWidget) {
                    IconButton(
                        onClick = {
                            tryProblem = action.problem()
                            if (tryProblem == null) {
                                isTrying = true
                                onTry(action) { isTrying = false; tryProblem = it }
                            }
                        },
                        enabled = !isTrying
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Try ${action.typeName}")
                    }
                }
                if (onMoveUp != null) {
                    IconButton(onClick = onMoveUp) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${action.typeName} up")
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove ${action.typeName}")
                }
            }
            ActionFields(action, placeholders, onChange)
            val silences = action is Action.SetSound || action is Action.DoNotDisturb
            if (silences && Access.DO_NOT_DISTURB in missingAccess) {
                SecondaryText("Automaton needs Do Not Disturb access for this. Choose Automaton in the list that opens.")
                TextButton(onClick = { onAllow(Access.DO_NOT_DISTURB) }) { Text("Allow") }
            }
            (tryProblem ?: action.problem().takeIf { showProblem })?.let { ProblemText(it) }
        }
    }
}

@Composable
private fun ActionFields(action: Action, placeholders: List<Placeholder>, onChange: (Action) -> Unit) {
    when (action) {
        is Action.Notify -> {
            ActionTextField("Title", action.title, placeholders) { onChange(action.copy(title = it)) }
            ActionTextField("Text (optional)", action.text, placeholders) { onChange(action.copy(text = it)) }
        }
        is Action.Alarm -> {
            ActionTextField("Title", action.title, placeholders) { onChange(action.copy(title = it)) }
            ActionTextField("Text (optional)", action.text, placeholders) { onChange(action.copy(text = it)) }
            SecondaryText("Stop it from its notification. It stops by itself after 5 minutes.")
        }
        is Action.Speak -> {
            ActionTextField("What to say", action.text, placeholders) { onChange(Action.Speak(it)) }
            SecondaryText("At the media volume.")
        }
        is Action.Ask -> {
            ActionTextField("Question", action.question, placeholders) { onChange(Action.Ask(it)) }
            SecondaryText("Asks in a notification. The actions below only run if you tap Yes within a few minutes.")
        }
        is Action.ShowOnWidget -> {
            ActionTextField("Text", action.text, placeholders) { onChange(Action.ShowOnWidget(it)) }
            SecondaryText("Leave it empty to remove the text. After saving, add this routine's widget to your home screen.")
        }
        is Action.SetSound -> {
            Choice(SoundMode.entries, action.mode, { it.label }) { onChange(Action.SetSound(it)) }
            SecondaryText(STAYS)
        }
        is Action.DoNotDisturb -> {
            OnOffChips(action.on) { onChange(Action.DoNotDisturb(it)) }
            SecondaryText(STAYS)
        }
        is Action.SetVolume -> {
            Choice(VolumeType.entries, action.type, { it.label }) { onChange(action.copy(type = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = action.percent.toFloat(),
                    onValueChange = { onChange(action.copy(percent = it.roundToInt())) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f)
                )
                Text("${action.percent}%", style = MaterialTheme.typography.titleMedium)
            }
        }
        is Action.Torch -> OnOffChips(action.on) { onChange(Action.Torch(it)) }
        is Action.Vibrate -> {}
        is Action.OpenApp -> {
            var isChoosing by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { isChoosing = true }) {
                Text(if (action.app.isEmpty()) "Choose an app" else appName(action.app))
            }
            SecondaryText(OPENS_LATER)
            if (isChoosing) {
                AppDialog(
                    allowAny = false,
                    onChoose = { isChoosing = false; onChange(Action.OpenApp(it)) },
                    onDismiss = { isChoosing = false }
                )
            }
        }
        is Action.OpenLink -> {
            ActionTextField("Link", action.url, placeholders, isLink = true) { onChange(Action.OpenLink(it)) }
            SecondaryText(OPENS_LATER)
        }
        is Action.CopyText -> ActionTextField("Text", action.text, placeholders) { onChange(Action.CopyText(it)) }
        is Action.Wait -> Choice(WAITS, action.seconds, ::duration) { onChange(Action.Wait(it)) }
    }
}

private val SoundMode.label
    get() = when (this) {
        SoundMode.SILENT -> "Silent"
        SoundMode.VIBRATE -> "Vibrate"
        SoundMode.NORMAL -> "Sound on"
    }

private const val STAYS = "It stays like this until something changes it, such as another routine."
private const val OPENS_LATER = "If Android doesn't allow this in the background, Automaton shows a notification to tap."

/** A text field with a button that puts one of the [placeholders] where the cursor is. */
@Composable
private fun ActionTextField(
    label: String,
    text: String,
    placeholders: List<Placeholder>,
    isLink: Boolean = false,
    onChange: (String) -> Unit
) {
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    // The text can change from outside, when actions are moved
    val shown = if (field.text == text) field else TextFieldValue(text, TextRange(text.length))
    var expanded by remember { mutableStateOf(false) }

    fun change(value: TextFieldValue) {
        field = value
        if (value.text != text) onChange(value.text)
    }

    OutlinedTextField(
        value = shown,
        onValueChange = ::change,
        label = { Text(label) },
        singleLine = isLink,
        keyboardOptions = if (isLink) {
            KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri)
        } else {
            KeyboardOptions(KeyboardCapitalization.Sentences)
        },
        trailingIcon = {
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Insert a value")
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    placeholders.forEach { placeholder ->
                        DropdownMenuItem(
                            text = { Text(placeholder.label) },
                            onClick = {
                                expanded = false
                                val start = shown.selection.min
                                change(
                                    TextFieldValue(
                                        shown.text.replaceRange(start, shown.selection.max, placeholder.key),
                                        TextRange(start + placeholder.key.length)
                                    )
                                )
                            }
                        )
                    }
                }
            }
        },
        supportingText = if (placeholders.any { it != Placeholder.BATTERY && it.key in text }) {
            { Text("Values in braces come from the trigger, so they are empty when you tap Run now") }
        } else null,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun <T> Choice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

@Composable
private fun OnOffChips(on: Boolean, onChange: (Boolean) -> Unit) =
    Choice(listOf(true, false), on, { if (it) "On" else "Off" }, onChange)

@Composable
private fun ProblemText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}
