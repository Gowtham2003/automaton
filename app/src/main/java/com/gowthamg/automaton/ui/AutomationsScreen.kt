package com.gowthamg.automaton.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Access
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.NO_CONDITIONS
import com.gowthamg.automaton.RunRecord
import com.gowthamg.automaton.TriggerManager
import com.gowthamg.automaton.missingSettings
import com.gowthamg.automaton.neededAccess

@Composable
fun AutomationsScreen(
    triggerManager: TriggerManager,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onToggle: (Automation) -> Unit,
    onOpen: (Automation) -> Unit,
    onNewAutomation: () -> Unit,
    onOpenPlayground: () -> Unit,
    onBrowsePlugins: () -> Unit,
    onBackup: () -> Unit
) {
    val automations = triggerManager.automations
    val neededAccess = automations.neededAccess(missingAccess)

    Scaffold(
        topBar = { TodayPanel(automations, triggerManager.runLogs) },
        floatingActionButton = { AddButton(onBrowsePlugins, onNewAutomation, onOpenPlayground) }
    ) { innerPadding ->
        if (automations.isEmpty()) {
            EmptyMessage(
                "No routines yet",
                "Install a ready-made one, or tap Add to make your own.",
                Modifier.padding(innerPadding)
            ) {
                Button(onClick = onBrowsePlugins) { Text("Browse plugins") }
                TextButton(onClick = onBackup) { Text("Restore a backup") }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                // Leaves room to scroll the last switch out from under the Add button
                contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp)
            ) {
                if (neededAccess != null) {
                    item(key = "access-hint") { AccessHint(neededAccess, onAllow = { onAllow(neededAccess) }) }
                }
                items(automations, key = { it.id }) { automation ->
                    AutomationRow(
                        automation = automation,
                        lastRun = triggerManager.runLogs.firstOrNull { it.automationId == automation.id },
                        onToggle = { onToggle(automation) },
                        onOpen = { onOpen(automation) }
                    )
                }
                item(key = "backup") { BackupRow(onBackup) }
            }
        }
    }
}

@Composable
private fun AddButton(onBrowsePlugins: () -> Unit, onNewAutomation: () -> Unit, onOpenPlayground: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ExtendedFloatingActionButton(
            onClick = { expanded = true },
            // The button hides its text from screen readers
            icon = { Icon(Icons.Filled.Add, contentDescription = "Add") },
            text = { Text("Add", style = MaterialTheme.typography.titleMedium) },
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Browse plugins") },
                leadingIcon = { Icon(AutomatonIcons.Plugin, contentDescription = null) },
                onClick = { expanded = false; onBrowsePlugins() }
            )
            DropdownMenuItem(
                text = { Text("Make a routine") },
                leadingIcon = { Icon(AutomatonIcons.Bolt, contentDescription = null) },
                onClick = { expanded = false; onNewAutomation() }
            )
            DropdownMenuItem(
                text = { Text("Try a script in the Playground") },
                leadingIcon = { Icon(AutomatonIcons.Activity, contentDescription = null) },
                onClick = { expanded = false; onOpenPlayground() }
            )
        }
    }
}

@Composable
private fun AccessHint(access: Access, onAllow: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when (access) {
                    Access.BACKGROUND -> "Android may stop your routines until you let Automaton run in the background."
                    Access.WIFI_NAMES -> "To recognise a Wi-Fi network by name, Android needs location switched on and " +
                        "allowed all the time. Automaton only reads the network's name."
                    Access.BLUETOOTH -> "To notice your Bluetooth devices, Automaton needs access to nearby devices."
                    Access.READ_NOTIFICATIONS -> "To notice notifications from other apps, Automaton needs notification " +
                        "access. It only looks at them while a routine needs it."
                    Access.DO_NOT_DISTURB -> "To silence your phone, Automaton needs Do Not Disturb access. Choose Automaton in " +
                        "the list that opens."
                    Access.EXACT_ALARMS -> "Daily routines may run late until you allow exact alarms."
                    Access.NOTIFICATIONS -> "Your routines can't show notifications until you allow them."
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAllow) { Text("Allow") }
        }
    }
}

/** At the end of what it saves. */
@Composable
private fun BackupRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NeutralTile(AutomatonIcons.Save, size = 48.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Back up or restore", style = MaterialTheme.typography.titleMedium)
            SecondaryText("Keep all your routines in a file")
        }
    }
}

@Composable
private fun AutomationRow(
    automation: Automation,
    lastRun: RunRecord?,
    onToggle: () -> Unit,
    onOpen: () -> Unit
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TriggerTile(automation.triggers.first(), active = automation.enabled)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                automation.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                automation.triggers.sentence() + if (automation.conditions == NO_CONDITIONS) "" else ", with conditions",
                style = MaterialTheme.typography.bodyMedium,
                color = quiet,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (automation.missingSettings().isNotEmpty()) {
                Text("Needs setup", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            } else if (lastRun != null) {
                Text(
                    text = "${if (lastRun.success) "Ran" else "Failed"} ${timeAgo(lastRun.triggeredAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (lastRun.success) quiet else MaterialTheme.colorScheme.error
                )
            }
        }
        Switch(
            checked = automation.enabled,
            onCheckedChange = { onToggle() },
            modifier = Modifier.semantics { contentDescription = automation.name }
        )
    }
}
