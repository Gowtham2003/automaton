package com.gowthamg.automaton.ui.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.ui.common.EmptyMessage
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.trigger.TriggerTile
import com.gowthamg.automaton.ui.trigger.sentence

/** Which [automations] a widget shows, or which one if it [isSingle]; [initial] and the saved result are their ids. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetSetupScreen(
    automations: List<Automation>,
    initial: Set<String>,
    isSingle: Boolean,
    onSave: (Set<String>) -> Unit,
    onBack: () -> Unit
) {
    var chosen by rememberSaveable { mutableStateOf(initial.toList()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isSingle) "Choose a routine" else "Choose routines") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.Close, contentDescription = "Cancel") }
                },
                actions = {
                    TextButton(
                        // Without those deleted since
                        onClick = { onSave(automations.map { it.id }.filter { it in chosen }.toSet()) },
                        enabled = automations.any { it.id in chosen }
                    ) { Text("Save") }
                }
            )
        }
    ) { innerPadding ->
        if (automations.isEmpty()) {
            EmptyMessage(
                "No routines yet",
                "Add one in Automaton first, then add the widget again.",
                Modifier.padding(innerPadding)
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            items(automations, key = { it.id }) { automation ->
                val isChosen = automation.id in chosen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isSingle) {
                                Modifier.selectable(isChosen, role = Role.RadioButton) { chosen = listOf(automation.id) }
                            } else {
                                Modifier.toggleable(isChosen, role = Role.Checkbox) { on ->
                                    chosen = if (on) chosen + automation.id else chosen - automation.id
                                }
                            }
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TriggerTile(automation.triggers.first(), active = automation.enabled)
                    Column(Modifier.weight(1f)) {
                        Text(
                            automation.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        SecondaryText(
                            if (automation.enabled) automation.triggers.sentence()
                            else "Off, so the widget can't run it"
                        )
                    }
                    if (isSingle) RadioButton(selected = isChosen, onClick = null)
                    else Checkbox(checked = isChosen, onCheckedChange = null)
                }
            }
        }
    }
}
