package com.gowthamg.pulse.ui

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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.pulse.RunRecord

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    runs: List<RunRecord>,
    /** Null shows every automation. */
    automationId: String?,
    onSelectAutomation: (String?) -> Unit
) {
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var failedOnly by rememberSaveable { mutableStateOf(false) }
    val shown = runs.filter { (automationId == null || it.automationId == automationId) && !(failedOnly && it.success) }

    Scaffold(topBar = { TopAppBar(title = { Text("Activity") }) }) { innerPadding ->
        if (runs.isEmpty()) {
            EmptyMessage(
                "No runs yet",
                "Automations will appear here after they run",
                Modifier.padding(innerPadding)
            )
        } else {
            Column(Modifier.padding(innerPadding)) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AutomationFilter(runs, automationId, onSelectAutomation, Modifier.weight(1f, fill = false))
                    FilterChip(
                        selected = failedOnly,
                        onClick = { failedOnly = !failedOnly },
                        label = { Text("Failed only") }
                    )
                }
                if (shown.isEmpty()) {
                    EmptyMessage("No matching runs", "Change the filters to see more")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(shown, key = { it.id }) { run ->
                            val expanded = expandedId == run.id
                            RunCard(run, expanded, onClick = { expandedId = if (expanded) null else run.id })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutomationFilter(
    runs: List<RunRecord>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    // Runs are newest first, so this uses each automation's latest name
    val names = runs.distinctBy { it.automationId }.associate { it.automationId to it.automationName }

    Box(modifier) {
        FilterChip(
            selected = selectedId != null,
            onClick = { expanded = true },
            label = {
                Text(
                    if (selectedId == null) "All automations" else names[selectedId] ?: "No runs",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("All automations") }, onClick = { onSelect(null); expanded = false })
            names.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); expanded = false })
            }
        }
    }
}

@Composable
internal fun RunCard(run: RunRecord, expanded: Boolean, showName: Boolean = true, onClick: () -> Unit) {
    val outputStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (showName) {
                        Text(
                            run.automationName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        timeAgo(run.triggeredAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (run.success) "OK" else "Failed",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (run.success) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = run.output.ifBlank { "(no output)" },
                    style = outputStyle,
                    color = if (run.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                )
            } else if (run.output.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = run.output,
                    style = outputStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

internal fun timeAgo(epochMs: Long): String {
    val diff = System.currentTimeMillis() - epochMs
    return when {
        diff < 60_000L      -> "just now"
        diff < 3_600_000L   -> "${diff / 60_000} min ago"
        diff < 86_400_000L  -> "${diff / 3_600_000} hr ago"
        diff < 172_800_000L -> "1 day ago"
        else                -> "${diff / 86_400_000} days ago"
    }
}
