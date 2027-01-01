package com.gowthamg.automaton.ui.plugin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.plugin.AutomatonPackage
import com.gowthamg.automaton.plugin.Change
import com.gowthamg.automaton.plugin.DiffLine
import com.gowthamg.automaton.plugin.diffLines
import com.gowthamg.automaton.plugin.newPermissions
import com.gowthamg.automaton.ui.trigger.AutomationHeader
import com.gowthamg.automaton.ui.common.ScriptSection
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SectionTitle
import com.gowthamg.automaton.ui.common.Steps
import com.gowthamg.automaton.ui.condition.steps
import com.gowthamg.automaton.ui.trigger.steps

private const val DIFF_CONTEXT = 2

/** What a plugin does and may use, shown before installing or updating it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginScreen(
    plugin: AutomatonPackage,
    isOfficial: Boolean,
    /** The automation made from this plugin, if there is one. */
    installed: Automation?,
    /** Why it can't be installed, or null if it can. */
    problem: String?,
    onInstall: () -> Unit,
    onUpdate: () -> Unit,
    onOpenInstalled: () -> Unit,
    onBack: () -> Unit
) {
    val installedVersion = installed?.plugin?.version
    val isUpdate = problem == null && installedVersion != null && plugin.info.version > installedVersion

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            AutomationHeader(plugin.name, plugin.triggers.first())
            PluginDetails(plugin.info.copy(official = isOfficial))
            if (plugin.info.homepage.isNotEmpty()) SecondaryText(plugin.info.homepage)

            when {
                problem != null -> Text(problem, color = MaterialTheme.colorScheme.error)
                installedVersion == null ->
                    Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text("Install") }
                isUpdate -> {
                    Button(onClick = onUpdate, modifier = Modifier.fillMaxWidth()) {
                        Text("Update to version ${plugin.info.version}")
                    }
                    SecondaryText("You have version $installedVersion. Your settings and triggers are kept.")
                    NewPermissions(installed.newPermissions(plugin), plugin)
                }
                else -> {
                    OutlinedButton(onClick = onOpenInstalled, modifier = Modifier.fillMaxWidth()) {
                        Text("Open installed plugin")
                    }
                    if (plugin.info.version < installedVersion) {
                        SecondaryText("You already have a newer version, $installedVersion.")
                    }
                }
            }

            SectionTitle("Runs when")
            Steps(plugin.triggers.steps() + plugin.conditions.steps())
            if (installed == null) SecondaryText("You can change this after installing.")

            PermissionList(plugin.permissions, plugin.settings)

            if (plugin.settings.isNotEmpty()) {
                SectionTitle("You can set")
                plugin.settings.forEach { Text(it.label) }
            }

            plugin.readme?.let {
                SectionTitle("About")
                Text(it)
            }

            if (plugin.warnings.isNotEmpty()) {
                SectionTitle("Notes")
                plugin.warnings.forEach { SecondaryText(it) }
            }

            if (isUpdate) ScriptChanges(installed.script, plugin.script)
            ScriptSection(plugin.script)
        }
    }
}

@Composable
private fun NewPermissions(added: Permissions, plugin: AutomatonPackage) {
    SectionTitle("New permissions")
    val summary = added.summarize(plugin.settings)
    if (summary.isEmpty()) {
        SecondaryText("It asks for nothing new.")
    } else {
        summary.forEach { PermissionRow(it) }
        SecondaryText("Updating turns this plugin off. Turn it on again if you agree to these.")
    }
}

@Composable
private fun ScriptChanges(old: String, new: String) {
    SectionTitle("Script changes")
    val lines = remember(old, new) { withContextOnly(diffLines(old, new)) }
    if (lines.isEmpty()) {
        SecondaryText("The script is the same.")
        return
    }
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    Column {
        lines.forEach { line ->
            val (mark, background) = when (line?.change) {
                Change.ADDED -> "+" to colors.primaryContainer
                Change.REMOVED -> "-" to colors.errorContainer
                else -> "" to Color.Transparent
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(background)
                    .padding(horizontal = 8.dp, vertical = 1.dp)
            ) {
                // In its own column, so that a wrapped line starting with "+" doesn't look added
                Text(mark, style = style, modifier = Modifier.width(16.dp))
                Text(line?.text ?: "…", style = style)
            }
        }
    }
}

/** Only the changed lines and a few around them; null marks lines that were left out. */
private fun withContextOnly(lines: List<DiffLine>): List<DiffLine?> {
    val shown = BooleanArray(lines.size)
    lines.forEachIndexed { i, line ->
        if (line.change != Change.NONE) {
            for (near in maxOf(0, i - DIFF_CONTEXT)..minOf(lines.lastIndex, i + DIFF_CONTEXT)) shown[near] = true
        }
    }
    if (shown.none { it }) return emptyList()
    return buildList {
        lines.forEachIndexed { i, line ->
            if (shown[i]) add(line) else if (isEmpty() || last() != null) add(null)
        }
    }
}
