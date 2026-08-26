package com.gowthamg.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.pulse.Automation
import com.gowthamg.pulse.RunRecord
import com.gowthamg.pulse.Setting
import com.gowthamg.pulse.SettingType
import com.gowthamg.pulse.missingSettings
import com.gowthamg.pulse.nextDailyAlarm
import java.text.SimpleDateFormat
import java.util.Date

private const val RECENT_RUNS = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationScreen(
    automation: Automation,
    runs: List<RunRecord>,
    isRunning: Boolean,
    onToggle: () -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onShowAllRuns: () -> Unit,
    onBack: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    val missing = automation.missingSettings()

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete automation?") },
            text = { Text("\"${automation.name}\" and its stored data will be permanently removed.") },
            confirmButton = {
                TextButton(onClick = { showDelete = false; onDelete() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(automation.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onEdit) { Text("Edit") }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            if (automation.plugin != null) {
                                DropdownMenuItem(
                                    text = { Text("Duplicate and edit") },
                                    onClick = { menuExpanded = false; onDuplicate() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                onClick = { menuExpanded = false; showDelete = true }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            automation.plugin?.let { plugin ->
                if (plugin.description.isNotEmpty()) Text(plugin.description)
                Text(
                    listOfNotNull(
                        "Official".takeIf { plugin.official },
                        plugin.author.ifEmpty { null },
                        "Version ${plugin.version}"
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Card(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .toggleable(automation.enabled, role = Role.Switch) { onToggle() }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (automation.enabled) "On" else "Off",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = automation.enabled, onCheckedChange = null)
                }
            }

            if (missing.isEmpty()) {
                Button(onClick = onRunNow, enabled = !isRunning, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text(if (isRunning) "Running…" else "Run now", Modifier.padding(start = 8.dp))
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Needs setup: ${missing.joinToString { it.label }}")
                        OutlinedButton(onClick = onEdit) { Text("Set up") }
                    }
                }
            }

            SectionTitle("Runs when")
            automation.triggers.forEach { Text(it.displayName) }
            if (automation.enabled) {
                nextDailyAlarm(automation.triggers, System.currentTimeMillis())?.let {
                    SecondaryText("Next daily run: ${SimpleDateFormat("EEEE HH:mm", LocalConfiguration.current.locales[0]).format(Date(it))}")
                }
            }

            if (automation.settings.isNotEmpty()) {
                SectionTitle("Settings")
                automation.settings.forEach { setting ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(setting.label, Modifier.weight(1f))
                        Text(automation.shownValue(setting), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            SectionTitle("Allowed to")
            val permissions = automation.permissions?.summarize(automation.settings)
            when {
                permissions == null -> SecondaryText("Written in the app, so it isn't restricted")
                permissions.isEmpty() -> SecondaryText("Nothing that needs permission")
                else -> permissions.forEach {
                    Text(
                        it.text,
                        color = if (it.isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            SectionTitle("Recent runs")
            if (runs.isEmpty()) {
                SecondaryText("None yet")
            } else {
                var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
                runs.take(RECENT_RUNS).forEach { run ->
                    val expanded = expandedId == run.id
                    RunCard(run, expanded, showName = false, onClick = { expandedId = if (expanded) null else run.id })
                }
                if (runs.size > RECENT_RUNS) {
                    TextButton(onClick = onShowAllRuns) { Text("Show all ${runs.size}") }
                }
            }

            var showScript by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { showScript = !showScript }) { Text(if (showScript) "Hide script" else "Show script") }
            if (showScript) {
                SelectionContainer {
                    Text(
                        automation.script,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            }
        }
    }
}

private fun Automation.shownValue(setting: Setting): String {
    val value = settingValues[setting.key] ?: setting.default
    return when {
        value == null -> "Not set"
        setting.type == SettingType.SECRET -> "Saved"
        value is Boolean -> if (value) "On" else "Off"
        else -> setting.inputFor(value).ifEmpty { "Empty" }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun SecondaryText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
