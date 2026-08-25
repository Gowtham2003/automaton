package com.gowthamg.pulse.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.pulse.Automation
import com.gowthamg.pulse.RunRecord
import com.gowthamg.pulse.Trigger
import com.gowthamg.pulse.TriggerManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationsScreen(
    triggerManager: TriggerManager,
    canScheduleExactAlarms: Boolean,
    onAllowExactAlarms: () -> Unit,
    onOpenPlayground: () -> Unit
) {
    var editTarget by remember { mutableStateOf<Automation?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    val showExactAlarmHint = !canScheduleExactAlarms &&
        triggerManager.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.DailyTime } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Automations") }) },
        floatingActionButton = {
            AddButton(onNewAutomation = { showCreate = true }, onOpenPlayground = onOpenPlayground)
        }
    ) { innerPadding ->
        if (triggerManager.automations.isEmpty()) {
            EmptyMessage("No automations yet", "Tap + to create one", Modifier.padding(innerPadding))
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                // Leaves room to scroll the last switch out from under the + button
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showExactAlarmHint) {
                    item(key = "exact-alarm-hint") { ExactAlarmHint(onAllowExactAlarms) }
                }
                items(triggerManager.automations, key = { it.id }) { automation ->
                    AutomationCard(
                        automation = automation,
                        lastRun = triggerManager.runLogs.firstOrNull { it.automationId == automation.id },
                        onToggle = { triggerManager.update(automation.copy(enabled = !automation.enabled)) },
                        onEdit = { editTarget = automation }
                    )
                }
            }
        }
    }

    if (showCreate) {
        EditAutomationDialog(
            automation = null,
            onSave = { triggerManager.add(it); showCreate = false },
            onDelete = null,
            onDismiss = { showCreate = false }
        )
    }

    editTarget?.let { target ->
        EditAutomationDialog(
            automation = target,
            onSave = { triggerManager.update(it); editTarget = null },
            onDelete = { triggerManager.remove(target.id); editTarget = null },
            onDismiss = { editTarget = null }
        )
    }
}

@Composable
private fun AddButton(onNewAutomation: () -> Unit, onOpenPlayground: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FloatingActionButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.Add, contentDescription = "Add")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("New automation") },
                onClick = { expanded = false; onNewAutomation() }
            )
            DropdownMenuItem(
                text = { Text("Try a script in the Playground") },
                onClick = { expanded = false; onOpenPlayground() }
            )
        }
    }
}

@Composable
private fun ExactAlarmHint(onAllow: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Daily automations may run late until you allow exact alarms.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAllow) { Text("Allow") }
        }
    }
}

@Composable
private fun AutomationCard(
    automation: Automation,
    lastRun: RunRecord?,
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEdit() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    automation.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    automation.triggers.joinToString(" · ") { it.displayName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (lastRun != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${if (lastRun.success) "Ran" else "Failed"} ${timeAgo(lastRun.triggeredAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (lastRun.success) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = automation.enabled, onCheckedChange = { onToggle() })
        }
    }
}
