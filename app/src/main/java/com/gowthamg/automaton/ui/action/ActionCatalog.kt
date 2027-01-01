package com.gowthamg.automaton.ui.action

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.ui.trigger.sentence
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.MediaCommand
import com.gowthamg.automaton.model.SoundMode
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.VolumeType
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.ui.common.AutomatonIcons
import com.gowthamg.automaton.ui.common.STEP_TILE_SIZE
import com.gowthamg.automaton.ui.common.Step
import com.gowthamg.automaton.ui.trigger.appName
import com.gowthamg.automaton.ui.trigger.timeOfDay

internal class ActionType(val name: String, val description: String, val action: Action)

/** One of each kind that can be added, as the user sees them. */
internal val ACTION_GROUPS = listOf(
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

internal val Action.typeName: String
    get() = ACTION_GROUPS.firstNotNullOf { (_, types) -> types.firstOrNull { it.action::class == this::class } }.name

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
internal fun ActionTile(action: Action, size: Dp = STEP_TILE_SIZE) = NeutralTile(action.icon, size)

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
internal fun Action.sentence(): String = when (this) {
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

internal val VolumeType.label
    get() = when (this) {
        VolumeType.MEDIA -> "Media"
        VolumeType.RING -> "Ring"
        VolumeType.NOTIFICATION -> "Notification"
        VolumeType.ALARM -> "Alarm"
    }

internal fun duration(seconds: Int) = when {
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

internal val MediaCommand.label
    get() = when (this) {
        MediaCommand.PLAY -> "Play"
        MediaCommand.PAUSE -> "Pause"
        MediaCommand.NEXT -> "Next"
        MediaCommand.PREVIOUS -> "Previous"
    }

internal val WallpaperScreen.label
    get() = when (this) {
        WallpaperScreen.BOTH -> "Both"
        WallpaperScreen.HOME -> "Home screen"
        WallpaperScreen.LOCK -> "Lock screen"
    }

internal val SoundMode.label
    get() = when (this) {
        SoundMode.SILENT -> "Silent"
        SoundMode.VIBRATE -> "Vibrate"
        SoundMode.NORMAL -> "Sound on"
    }
