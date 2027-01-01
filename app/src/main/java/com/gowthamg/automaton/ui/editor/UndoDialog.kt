package com.gowthamg.automaton.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.ui.action.ActionRows
import com.gowthamg.automaton.ui.action.suggestedName
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.trigger.TimeButton
import com.gowthamg.automaton.ui.trigger.TriggerRows
import com.gowthamg.automaton.ui.trigger.TriggerTile

/** Offers to add [undo], which has no name yet, right after the user saved the automation called [name]. */
@Composable
internal fun UndoDialog(name: String, undo: Automation, onAdd: (Automation) -> Unit, onDismiss: () -> Unit) {
    val daily = undo.triggers.single() as? Trigger.DailyTime
    // The time is a guess, so the user can change it here
    var minutes by rememberSaveable { mutableIntStateOf(daily?.let { it.hour * 60 + it.minute } ?: 0) }
    val triggers = if (daily == null) undo.triggers else listOf(daily.copy(hour = minutes / 60, minute = minutes % 60))
    val undoName = suggestedName(triggers, undo.actions.orEmpty()).orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Undo it afterwards?") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("What “$name” changes stays that way. Automaton can add a second routine to change it back:")
                if (daily == null) TriggerRows(triggers)
                else Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TriggerTile(daily, size = 36.dp)
                    Text("Every day at")
                    TimeButton(minutes / 60, minutes % 60) { hour, minute -> minutes = hour * 60 + minute }
                }
                ActionRows(undo.actions.orEmpty())
                SecondaryText("It also does this if you made the change yourself.")
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(undo.copy(name = undoName, triggers = triggers)) }) { Text("Add it") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } }
    )
}
