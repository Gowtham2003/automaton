package com.gowthamg.pulse.ui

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
import com.gowthamg.pulse.Access
import com.gowthamg.pulse.Automation
import com.gowthamg.pulse.NO_CONDITIONS
import com.gowthamg.pulse.RunRecord
import com.gowthamg.pulse.TriggerManager
import com.gowthamg.pulse.missingSettings
import com.gowthamg.pulse.neededAccess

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
    onRestore: () -> Unit
) {
    val automations = triggerManager.automations
    val neededAccess = automations.neededAccess(missingAccess)

    Scaffold(
        topBar = { TodayPanel(automations, triggerManager.runLogs) },
        floatingActionButton = { AddButton(onBrowsePlugins, onNewAutomation, onOpenPlayground) }
    ) { innerPadding ->
        if (automations.isEmpty()) {
            EmptyMessage(
                "No automations yet",
                "Install a ready-made one, or tap Add to make your own.",
                Modifier.padding(innerPadding)
            ) {
                Button(onClick = onBrowsePlugins) { Text("Browse plugins") }
                TextButton(onClick = onRestore) { Text("Restore a backup") }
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
                leadingIcon = { Icon(PulseIcons.Plugin, contentDescription = null) },
                onClick = { expanded = false; onBrowsePlugins() }
            )
            DropdownMenuItem(
                text = { Text("Make an automation") },
                leadingIcon = { Icon(PulseIcons.Bolt, contentDescription = null) },
                onClick = { expanded = false; onNewAutomation() }
            )
            DropdownMenuItem(
                text = { Text("Try a script in the Playground") },
                leadingIcon = { Icon(PulseIcons.Pulse, contentDescription = null) },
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
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when (access) {
                    Access.BACKGROUND -> "Android may stop your automations until you let Pulse run in the background."
                    Access.WIFI_NAMES -> "To recognise a Wi-Fi network by name, Android needs location switched on and " +
                        "allowed all the time. Pulse only reads the network's name."
                    Access.BLUETOOTH -> "To notice your Bluetooth devices, Pulse needs access to nearby devices."
                    Access.READ_NOTIFICATIONS -> "To notice notifications from other apps, Pulse needs notification " +
                        "access. It only looks at them while an automation needs it."
                    Access.DO_NOT_DISTURB -> "To silence your phone, Pulse needs Do Not Disturb access. Choose Pulse in " +
                        "the list that opens."
                    Access.EXACT_ALARMS -> "Daily automations may run late until you allow exact alarms."
                    Access.NOTIFICATIONS -> "Your automations can't show notifications until you allow them."
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAllow) { Text("Allow") }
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
