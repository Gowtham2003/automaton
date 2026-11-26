package com.gowthamg.automaton.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.AutomatonPackage
import com.gowthamg.automaton.InvalidPackageException
import com.gowthamg.automaton.PluginImport
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    officialPlugins: List<AutomatonPackage>,
    /** Installed versions by plugin ID. */
    installedVersions: Map<String, Int>,
    onOpen: (AutomatonPackage) -> Unit,
    /** A package was read and is ready as [PluginImport.pending]. */
    onImported: () -> Unit,
    onBackup: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isImporting by remember { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var showLink by rememberSaveable { mutableStateOf(false) }

    fun import(read: suspend () -> Unit) {
        scope.launch {
            isImporting = true
            try {
                read()
                onImported()
            } catch (e: InvalidPackageException) {
                problem = e.message
            } finally {
                isImporting = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) import { PluginImport.fromFile(context, uri) }
    }

    if (showLink) {
        LinkDialog(
            onConfirm = { address -> showLink = false; import { PluginImport.fromLink(context, address) } },
            onDismiss = { showLink = false }
        )
    }
    problem?.let {
        AlertDialog(
            onDismissRequest = { problem = null },
            title = { Text("Can't open this plugin") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { problem = null }) { Text("OK") } }
        )
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Explore") }) }) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(officialPlugins, key = { it.info.id }) { plugin ->
                PluginCard(plugin, installedVersions[plugin.info.id], onClick = { onOpen(plugin) })
            }
            item(key = "import") {
                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("From somewhere else")
                    SecondaryText(
                        "Plugins made by other people are .automaton files. You can see what one is allowed to do before you install it."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Android doesn't know the .automaton type, so nothing can be filtered out
                        FilledTonalButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !isImporting) {
                            Text("Choose a file")
                        }
                        FilledTonalButton(onClick = { showLink = true }, enabled = !isImporting) { Text("Use a link") }
                    }
                    if (isImporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            item(key = "backup") {
                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Your routines")
                    SecondaryText("Save them all to a file, or bring them back on another phone.")
                    FilledTonalButton(onClick = onBackup) { Text("Back up or restore") }
                }
            }
        }
    }
}

/** In the colour of the trigger that starts the plugin. */
@Composable
private fun PluginCard(plugin: AutomatonPackage, installedVersion: Int?, onClick: () -> Unit) {
    val trigger = plugin.triggers.first()
    val colors = trigger.colors
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = colors.container, contentColor = colors.content),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(plugin.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                TriggerIcon(trigger)
            }
            Text(plugin.info.description, style = MaterialTheme.typography.bodyLarge)
            if (installedVersion != null) {
                Text(
                    if (plugin.info.version > installedVersion) "Update available" else "Installed",
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

@Composable
private fun LinkDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link to a plugin") },
        text = {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Link to the .automaton file") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(address.trim()) }, enabled = address.length > "https://".length) {
                Text("Open")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
