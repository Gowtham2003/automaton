package com.gowthamg.automaton.ui.action

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.BRIGHTNESS_LEVELS
import com.gowthamg.automaton.model.MediaCommand
import com.gowthamg.automaton.model.Placeholder
import com.gowthamg.automaton.model.SCREEN_TIMEOUTS
import com.gowthamg.automaton.model.SoundMode
import com.gowthamg.automaton.model.VolumeType
import com.gowthamg.automaton.model.WAITS
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.model.dndWarning
import com.gowthamg.automaton.model.silentWarning
import com.gowthamg.automaton.ui.code.CodeField
import com.gowthamg.automaton.ui.code.ScriptHelpSheet
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.appName
import com.gowthamg.automaton.ui.trigger.AppDialog
import kotlin.math.roundToInt

@Composable
internal fun ActionFields(action: Action, placeholders: List<Placeholder>, onChange: (Action) -> Unit) {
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
            Stays()
            if (LocalPutsBack.current && action.mode == SoundMode.SILENT) {
                val warning = silentWarning(Build.VERSION.SDK_INT)
                SecondaryText(warning.text)
                if (warning.offersDnd) {
                    TextButton(onClick = { onChange(Action.DoNotDisturb(true)) }) { Text("Use Do Not Disturb instead") }
                }
            }
        }
        is Action.DoNotDisturb -> {
            OnOffChips(action.on) { onChange(Action.DoNotDisturb(it)) }
            Stays()
            if (LocalPutsBack.current && action.on) dndWarning(Build.VERSION.SDK_INT)?.let { SecondaryText(it) }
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
            Stays()
        }
        is Action.SetScreenTimeout -> {
            Choice(SCREEN_TIMEOUTS, action.seconds, ::duration) { onChange(Action.SetScreenTimeout(it)) }
            Stays()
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

/** Whether the routine being edited puts back what it changes, so that it doesn't stay. */
internal val LocalPutsBack = compositionLocalOf { false }

private const val STAYS = "It stays like this until something changes it, such as another routine."

@Composable
private fun Stays() {
    if (!LocalPutsBack.current) SecondaryText(STAYS)
}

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
