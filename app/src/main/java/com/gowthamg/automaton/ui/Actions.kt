package com.gowthamg.automaton.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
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
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.BRIGHTNESS_LEVELS
import com.gowthamg.automaton.JsBridge
import com.gowthamg.automaton.MediaCommand
import com.gowthamg.automaton.Placeholder
import com.gowthamg.automaton.SCREEN_TIMEOUTS
import com.gowthamg.automaton.SoundMode
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.VolumeType
import com.gowthamg.automaton.WAITS
import com.gowthamg.automaton.calls
import com.gowthamg.automaton.script.functionsNeeding
import com.gowthamg.automaton.WallpaperScreen
import com.gowthamg.automaton.cleaned
import com.gowthamg.automaton.problem
import com.gowthamg.automaton.toScript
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
        ActionType("Control media", "Play, pause or skip", Action.ControlMedia(MediaCommand.PAUSE)),
        ActionType("Torch", "Turn it on or off", Action.Torch(true)),
        ActionType("Set brightness", "A level, or automatic", Action.SetBrightness(50)),
        ActionType("Set screen timeout", "How long the screen stays on", Action.SetScreenTimeout(60)),
        ActionType("Set wallpaper", "A picture from a link", Action.SetWallpaper("", WallpaperScreen.BOTH)),
        ActionType("Vibrate", "Once, for half a second", Action.Vibrate)
    ),
    "Open or copy" to listOf(
        ActionType("Open an app", "Any app on this phone", Action.OpenApp("")),
        ActionType("Open a link", "In the browser or the app it belongs to", Action.OpenLink("")),
        ActionType("Copy text", "Ready to paste in any app", Action.CopyText(""))
    ),
    "Timing" to listOf(
        ActionType("Wait", "Before the next action", Action.Wait(10))
    ),
    "Other routines" to listOf(
        ActionType("Run a routine", "Starts another one of yours", Action.RunRoutine(""))
    ),
    "With code" to listOf(
        ActionType("Run JavaScript", "For what the other actions can't do", Action.RunCode("", ""))
    )
)

/** The routines an action can name: all of them, or in the editor all but the one being edited. */
internal val LocalRoutines = compositionLocalOf<List<Automation>> { emptyList() }

private val Action.typeName: String
    get() = ACTION_GROUPS.firstNotNullOf { (_, types) -> types.firstOrNull { it.action::class == this::class } }.name

internal val ActionDraftsSaver =
    draftsSaver<Action>(encode = { ActionJson.encode(it).toString() }, decode = { ActionJson.decode(JSONArray(it)) })

/** Closed, unless there is something left to fill in. */
internal fun List<Action>.toDrafts(routines: Set<String>? = null) =
    map { Draft(it, isOpen = it.problem(routines) != null) }.toMutableStateList()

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
        is Action.ControlMedia -> AutomatonIcons.PlayPause
        is Action.Torch -> AutomatonIcons.Torch
        is Action.SetBrightness -> AutomatonIcons.Brightness
        is Action.SetScreenTimeout -> AutomatonIcons.Screen
        is Action.Vibrate -> AutomatonIcons.Vibrate
        is Action.OpenApp -> AutomatonIcons.Open
        is Action.OpenLink -> AutomatonIcons.Link
        is Action.SetWallpaper -> AutomatonIcons.Picture
        is Action.CopyText -> AutomatonIcons.Copy
        is Action.Wait -> AutomatonIcons.Hourglass
        is Action.RunCode -> AutomatonIcons.Code
        is Action.RunRoutine -> AutomatonIcons.Bolt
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
    is Action.SetBrightness ->
        if (percent == null) "Set the brightness to automatic" else "Set the brightness to $percent%"
    is Action.SetScreenTimeout -> "Turn the screen off after ${duration(seconds)}"
    is Action.Vibrate -> "Vibrate"
    is Action.ControlMedia -> when (command) {
        MediaCommand.PLAY -> "Play media"
        MediaCommand.PAUSE -> "Pause media"
        MediaCommand.NEXT -> "Skip to the next track"
        MediaCommand.PREVIOUS -> "Go back to the previous track"
    }
    is Action.OpenApp -> "Open ${appName(app)}"
    is Action.OpenLink -> "Open $url"
    is Action.SetWallpaper -> when (screen) {
        WallpaperScreen.BOTH -> "Set the wallpaper"
        WallpaperScreen.HOME -> "Set the home screen wallpaper"
        WallpaperScreen.LOCK -> "Set the lock screen wallpaper"
    }
    is Action.CopyText -> "Copy “$text”"
    is Action.Wait -> "Wait ${duration(seconds)}"
    is Action.RunCode -> description.trim().ifEmpty { typeName }
    is Action.RunRoutine -> if (routine.isEmpty()) "Run another routine" else {
        LocalRoutines.current.firstOrNull { it.id == routine }?.let { "Run “${it.name}”" } ?: "Run a routine that was deleted"
    }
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

private val UNFINISHED = Regex(""" \([^()]* yet\)$""")

/** For example "Silence the phone when the charger is connected", or null without any actions. */
@Composable
internal fun suggestedName(triggers: List<Trigger>, actions: List<Action>): String? {
    val main = actions.firstOrNull { it !is Action.Ask && it !is Action.Wait } ?: actions.firstOrNull() ?: return null
    val what = when (main) {
        is Action.SetSound, is Action.DoNotDisturb, is Action.SetVolume, is Action.Torch, is Action.Vibrate,
        is Action.ControlMedia, is Action.SetBrightness, is Action.SetScreenTimeout -> main.sentence()
        is Action.OpenApp -> if (main.app.isEmpty()) main.typeName else main.sentence()
        is Action.RunRoutine -> if (main.routine.isEmpty()) main.typeName else main.sentence()
        // The user's own text could be long
        else -> main.typeName
    }
    val trigger = triggers.firstOrNull { it !is Trigger.Manual } ?: return what
    if (trigger is Trigger.DailyTime) return "$what at ${timeOfDay(trigger.hour, trigger.minute)}"
    // What is still to be set up, such as "(no location yet)", doesn't belong in a name
    val whenItRuns = trigger.sentence().replace(UNFINISHED, "")
    return "$what ${whenItRuns.replaceFirstChar { it.lowercase() }}"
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
    // One has its own button
    if (drafts.size > 1) TryAll(drafts, onTry)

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
private fun TryAll(drafts: List<Draft<Action>>, onTry: OnTry) {
    val actions = drafts.map { it.value }
    val routines = LocalRoutines.current.map { it.id }.toSet()
    var isTrying by remember { mutableStateOf(false) }
    // Forgotten when the actions change
    var problem by remember(actions) { mutableStateOf<String?>(null) }
    var output by remember(actions) { mutableStateOf<List<JsBridge.OutputLine>?>(null) }

    OutlinedButton(
        onClick = {
            val unfinished = drafts.filter { it.value.problem(routines) != null }
            unfinished.forEach { it.isOpen = true }
            problem = if (unfinished.isEmpty()) actions.problem() else "Fill in every action first"
            if (problem == null) {
                isTrying = true
                onTry(actions) { isTrying = false; output = it }
            }
        },
        enabled = !isTrying,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(if (isTrying) "Trying…" else "Try all actions", Modifier.padding(start = 8.dp))
    }
    problem?.let { ProblemText(it) }
    output?.let { TryResult(actions, it) }
    SecondaryText("Does them now, without checking “Only if”.")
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
        is Action.SetBrightness -> {
            Choice(BRIGHTNESS_LEVELS, action.percent, { if (it == null) "Automatic" else "$it%" }) {
                onChange(Action.SetBrightness(it))
            }
            SecondaryText(STAYS)
        }
        is Action.SetScreenTimeout -> {
            Choice(SCREEN_TIMEOUTS, action.seconds, ::duration) { onChange(Action.SetScreenTimeout(it)) }
            SecondaryText(STAYS)
        }
        is Action.Vibrate -> {}
        is Action.ControlMedia -> {
            Choice(MediaCommand.entries, action.command, { it.label }) { onChange(Action.ControlMedia(it)) }
            SecondaryText("Controls the app that played last, like the buttons on headphones.")
        }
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
        is Action.SetWallpaper -> {
            ActionTextField("Image link", action.url, placeholders, isLink = true) { onChange(action.copy(url = it)) }
            Choice(WallpaperScreen.entries, action.screen, { it.label }) { onChange(action.copy(screen = it)) }
            SecondaryText("The middle of the picture is used. Your old wallpaper isn't kept.")
        }
        is Action.CopyText -> ActionTextField("Text", action.text, placeholders) { onChange(Action.CopyText(it)) }
        is Action.Wait -> Choice(WAITS, action.seconds, ::duration) { onChange(Action.Wait(it)) }
        is Action.RunRoutine -> {
            val routines = LocalRoutines.current
            var isChoosing by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { isChoosing = true }, enabled = routines.isNotEmpty()) {
                    Text(routines.firstOrNull { it.id == action.routine }?.name ?: "Choose a routine")
                }
                DropdownMenu(expanded = isChoosing, onDismissRequest = { isChoosing = false }) {
                    routines.forEach { routine ->
                        DropdownMenuItem(
                            text = { Text(routine.name) },
                            onClick = { isChoosing = false; onChange(Action.RunRoutine(routine.id)) }
                        )
                    }
                }
            }
            SecondaryText(
                if (routines.isEmpty()) "You have no other routine to run yet."
                else "Starts it and goes on without waiting. It has to be on, and its “Only if” is checked."
            )
        }
        is Action.RunCode -> {
            var showHelp by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = action.description,
                onValueChange = { onChange(action.copy(description = it)) },
                label = { Text("What it does (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
            CodeField(
                action.code,
                onCodeChange = { onChange(action.copy(code = it)) },
                label = "JavaScript",
                background = MaterialTheme.colorScheme.surfaceContainer,
                minHeight = 120.dp
            )
            SecondaryText("“return” stops the routine, so the actions below don't run. To skip only part of this code, put that part inside an “if”.")
            TextButton(onClick = { showHelp = true }) { Text("Script help") }
            if (showHelp) ScriptHelpSheet(onDismiss = { showHelp = false })
        }
    }
}

private val MediaCommand.label
    get() = when (this) {
        MediaCommand.PLAY -> "Play"
        MediaCommand.PAUSE -> "Pause"
        MediaCommand.NEXT -> "Next"
        MediaCommand.PREVIOUS -> "Previous"
    }

private val WallpaperScreen.label
    get() = when (this) {
        WallpaperScreen.BOTH -> "Both"
        WallpaperScreen.HOME -> "Home screen"
        WallpaperScreen.LOCK -> "Lock screen"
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
    var expanded by remember { mutableStateOf(false) }

    fun change(value: TextFieldValue) {
        field = value
        if (value.text != text) onChange(value.text)
    }

    OutlinedTextField(
        value = field,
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
                                val start = field.selection.min
                                change(
                                    TextFieldValue(
                                        field.text.replaceRange(start, field.selection.max, placeholder.key),
                                        TextRange(start + placeholder.key.length)
                                    )
                                )
                            }
                        )
                    }
                }
            }
        },
        supportingText = if (placeholders.any { it !in setOf(Placeholder.BATTERY, Placeholder.DATE) && it.key in text }) {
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
