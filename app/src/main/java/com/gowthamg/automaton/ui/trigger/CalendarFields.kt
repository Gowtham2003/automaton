package com.gowthamg.automaton.ui.trigger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.phone.readCalendars
import com.gowthamg.automaton.ui.common.SecondaryText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val OFFSETS = listOf(0, 5, 10, 15, 30)

@Composable
internal fun CalendarFields(
    trigger: Trigger.CalendarEvent,
    isAllowed: Boolean,
    onAllow: () -> Unit,
    onChange: (Trigger.CalendarEvent) -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(trigger.atStart, onClick = { onChange(trigger.copy(atStart = true)) }, label = { Text("Starts") })
        FilterChip(!trigger.atStart, onClick = { onChange(trigger.copy(atStart = false)) }, label = { Text("Ends") })
    }
    if (isAllowed) CalendarPicker(trigger.calendar, trigger.account) { calendar, account ->
        onChange(trigger.copy(calendar = calendar, account = account))
    }
    else {
        SecondaryText("To run this and let you choose a calendar, Automaton needs to read your calendar.")
        TextButton(onClick = onAllow) { Text("Allow") }
    }
    OutlinedTextField(
        value = trigger.words,
        onValueChange = { onChange(trigger.copy(words = it)) },
        label = { Text("Title contains") },
        placeholder = { Text("Any event") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    SecondaryText(if (trigger.atStart) "Run early by" else "Run late by")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OFFSETS.forEach { minutes ->
            FilterChip(
                selected = trigger.offset == minutes,
                onClick = { onChange(trigger.copy(offset = minutes)) },
                label = { Text(if (minutes == 0) "On time" else "$minutes min") }
            )
        }
    }
    SecondaryText("All-day, declined, cancelled and free events are ignored.")
}

@Composable
internal fun CalendarPicker(calendar: String, account: String, onPick: (calendar: String, account: String) -> Unit) {
    val context = LocalContext.current
    var isOpen by remember { mutableStateOf(false) }
    // Null until read
    val calendars by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) { context.readCalendars() }
    }
    val isMissing = calendar.isNotEmpty() && calendars?.contains(calendar to account) == false

    Box {
        OutlinedButton(onClick = { isOpen = true }) {
            Text(calendar.ifEmpty { "Any calendar" })
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            DropdownMenuItem(
                text = { Text("Any calendar") },
                onClick = { isOpen = false; onPick("", "") }
            )
            calendars.orEmpty().forEach { (name, owner) ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(name)
                            if (owner != name) SecondaryText(owner)
                        }
                    },
                    onClick = { isOpen = false; onPick(name, owner) }
                )
            }
        }
    }
    if (isMissing) SecondaryText("This calendar isn't on this phone, so choose another.")
}
