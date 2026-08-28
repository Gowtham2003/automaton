package com.gowthamg.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.pulse.PulsePackage

/** What a plugin does and may use, shown before installing it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginScreen(
    plugin: PulsePackage,
    isOfficial: Boolean,
    isInstalled: Boolean,
    onInstall: () -> Unit,
    onOpenInstalled: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(plugin.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PluginDetails(plugin.info.copy(official = isOfficial))

            if (isInstalled) {
                OutlinedButton(onClick = onOpenInstalled, modifier = Modifier.fillMaxWidth()) {
                    Text("Installed. Open")
                }
            } else {
                Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text("Install") }
            }

            SectionTitle("Runs when")
            plugin.triggers.forEach { Text(it.displayName) }
            SecondaryText("You can change this after installing")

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

            ScriptSection(plugin.script)
        }
    }
}
