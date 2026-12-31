package com.gowthamg.automaton.ui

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
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.readCalendars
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
    if (isAllowed) CalendarPicker(trigger, onChange)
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
    SecondaryText("All-day, declined and \"free\" events don't count.")
}

@Composable
private fun CalendarPicker(trigger: Trigger.CalendarEvent, onChange: (Trigger.CalendarEvent) -> Unit) {
    val context = LocalContext.current
    var isOpen by remember { mutableStateOf(false) }
    // Null until read
    val calendars by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) { context.readCalendars() }
    }
    val isMissing = trigger.calendar.isNotEmpty() &&
        calendars?.contains(trigger.calendar to trigger.account) == false

    Box {
        OutlinedButton(onClick = { isOpen = true }) {
            Text(if (trigger.calendar.isEmpty()) "Any calendar" else trigger.calendar)
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            DropdownMenuItem(
                text = { Text("Any calendar") },
                onClick = { isOpen = false; onChange(trigger.copy(calendar = "", account = "")) }
            )
            calendars.orEmpty().forEach { (name, account) ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(name)
                            if (account != name) SecondaryText(account)
                        }
                    },
                    onClick = { isOpen = false; onChange(trigger.copy(calendar = name, account = account)) }
                )
            }
        }
    }
    if (isMissing) SecondaryText("This calendar isn't on this phone, so choose another.")
}
