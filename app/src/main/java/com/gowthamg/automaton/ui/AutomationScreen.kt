package com.gowthamg.automaton.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.NO_CONDITIONS
import com.gowthamg.automaton.PermissionSummary
import com.gowthamg.automaton.Permissions
import com.gowthamg.automaton.PluginInfo
import com.gowthamg.automaton.RunRecord
import com.gowthamg.automaton.RunStats
import com.gowthamg.automaton.Setting
import com.gowthamg.automaton.SettingType
import com.gowthamg.automaton.Tiles
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.durationText
import com.gowthamg.automaton.missingSettings
import com.gowthamg.automaton.nextAlarm
import java.text.SimpleDateFormat
import java.util.Date

private const val RECENT_RUNS = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationScreen(
    automation: Automation,
    runs: List<RunRecord>,
    isRunning: Boolean,
    hasFreeTile: Boolean,
    onAddTile: () -> Unit,
    onRemoveTile: () -> Unit,
    onToggle: () -> Unit,
    onRunNow: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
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
            title = { Text("Delete routine?") },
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
                title = {},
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
                            } else {
                                DropdownMenuItem(
                                    text = { Text("Export as plugin") },
                                    onClick = { menuExpanded = false; onExport() }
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
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AutomationHeader(automation.name, automation.triggers.first(), active = automation.enabled)
            automation.plugin?.let { PluginDetails(it) }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.run {
                        if (automation.enabled) primaryContainer else surfaceContainerHighest
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .toggleable(automation.enabled, role = Role.Switch) { onToggle() }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (automation.enabled) "On" else "Off",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        if (automation.enabled) {
                            nextAlarm(automation.triggers, System.currentTimeMillis())?.let {
                                val time = "${weekday(it)} at ${timeOfDay(it)}"
                                // Whether the conditions will be met then isn't known yet
                                Text(
                                    if (automation.conditions == NO_CONDITIONS) "Next scheduled run: $time"
                                    else "Next check: $time"
                                )
                            }
                        }
                    }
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
            TriggerRows(automation.triggers)
            ConditionSection(automation.conditions)
            automation.actions?.let { ActionSection(it) }

            TileSection(automation.tileSlot, hasFreeTile, onAddTile, onRemoveTile)

            if (automation.settings.isNotEmpty()) {
                SectionTitle("Settings")
                automation.settings.forEach { setting ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(setting.label, Modifier.weight(1f))
                        Text(automation.shownValue(setting), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            PermissionList(automation.permissions, automation.settings)

            SectionTitle("Recent runs")
            if (runs.isEmpty()) {
                SecondaryText("None yet")
            } else {
                var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
                RunStrip(runs)
                RunFigures(RunStats(runs))
                runs.take(RECENT_RUNS).forEach { run ->
                    val expanded = expandedId == run.id
                    RunRow(
                        run = run,
                        time = timeAgo(run.triggeredAt),
                        expanded = expanded,
                        onClick = { expandedId = if (expanded) null else run.id },
                        showName = false
                    )
                }
                if (runs.size > RECENT_RUNS) {
                    TextButton(onClick = onShowAllRuns) { Text("Show all ${runs.size}") }
                }
            }

            ScriptSection(automation.script)
        }
    }
}

/** How the kept runs went, in a few numbers. */
@Composable
private fun RunFigures(stats: RunStats) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Figure("${stats.count}", if (stats.count == 1) "run" else "runs", Modifier.weight(1f))
        stats.successPercent?.let { Figure("$it%", "succeeded", Modifier.weight(1f)) }
        stats.usualDurationMs?.let { Figure(durationText(it), "usual time", Modifier.weight(1f)) }
    }
    stats.usualLateMs?.takeIf { it >= NOTABLE_DELAY_MS }?.let {
        SecondaryText("Your phone usually starts it ${durationText(it)} late.")
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    // Read out together by screen readers
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        SecondaryText(label)
    }
}

@Composable
private fun TileSection(slot: Int?, hasFreeTile: Boolean, onAdd: () -> Unit, onRemove: () -> Unit) {
    SectionTitle("Quick Settings")
    when {
        slot != null -> {
            SecondaryText(
                "Tap its tile to run it while it's turned on. If you don't see the tile, edit your Quick Settings " +
                    "panel and add \"${Tiles.label(slot)}\"."
            )
            OutlinedButton(onClick = onRemove) { Text("Remove tile") }
        }
        hasFreeTile -> {
            SecondaryText("Run it from the panel you pull down from the top of the screen.")
            OutlinedButton(onClick = onAdd) { Text("Add tile") }
        }
        else -> SecondaryText(
            "All ${Tiles.SLOTS.last} tiles are in use. Remove one from another routine to use it here."
        )
    }
}

@Composable
private fun weekday(epochMs: Long): String =
    SimpleDateFormat("EEEE", LocalConfiguration.current.locales[0]).format(Date(epochMs))

/** The name and what kind of trigger starts it, at the top of an automation's or plugin's page. */
@Composable
internal fun AutomationHeader(name: String, trigger: Trigger, active: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        TriggerTile(trigger, size = 64.dp, active = active)
        Text(name, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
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
internal fun PluginDetails(plugin: PluginInfo) {
    if (plugin.description.isNotEmpty()) Text(plugin.description)
    val source = when {
        plugin.official -> "Official plugin"
        plugin.author.isNotEmpty() -> "Plugin by ${plugin.author}"
        else -> "Plugin"
    }
    SecondaryText("$source, version ${plugin.version}")
}

/** Null [permissions] mean the script isn't restricted. */
@Composable
internal fun PermissionList(permissions: Permissions?, settings: List<Setting>) {
    SectionTitle("Allowed to")
    val summary = permissions?.summarize(settings)
    when {
        summary == null -> SecondaryText("Written in the app, so it isn't restricted")
        summary.isEmpty() -> SecondaryText("Nothing that needs permission")
        else -> summary.forEach { PermissionRow(it) }
    }
}

@Composable
internal fun PermissionRow(permission: PermissionSummary) {
    val color = MaterialTheme.colorScheme.run { if (permission.isWarning) error else onSurface }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(
            if (permission.isWarning) Icons.Filled.Warning else Icons.Filled.Check,
            contentDescription = if (permission.isWarning) "Warning" else null,
            tint = MaterialTheme.colorScheme.run { if (permission.isWarning) error else primary }
        )
        Text(permission.text, color = color)
    }
}

@Composable
internal fun ScriptSection(script: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide script" else "Show script") }
    if (expanded) {
        SelectionContainer {
            Text(script, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(top = 16.dp)
            .semantics { heading() }
    )
}

@Composable
internal fun SecondaryText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
