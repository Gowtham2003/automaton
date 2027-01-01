package com.gowthamg.automaton.ui.plugin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.PermissionSummary
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PluginInfo
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SectionTitle

@Composable
internal fun PluginDetails(plugin: PluginInfo) {
    if (plugin.description.isNotEmpty()) Text(plugin.description)
    PluginSource(plugin)
}

@Composable
internal fun PluginSource(plugin: PluginInfo) {
    val source = when {
        plugin.official -> "Official plugin"
        plugin.author.isNotEmpty() -> "Plugin by ${plugin.author}"
        else -> "Plugin"
    }
    SecondaryText("$source, version ${plugin.version}")
}

@Composable
internal fun PermissionList(permissions: Permissions, settings: List<Setting>) {
    SectionTitle("Allowed to")
    val summary = permissions.summarize(settings)
    if (summary.isEmpty()) SecondaryText("Nothing that needs permission")
    summary.forEach { PermissionRow(it) }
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
