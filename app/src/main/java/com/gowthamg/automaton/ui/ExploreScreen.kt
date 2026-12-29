package com.gowthamg.automaton.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gowthamg.automaton.AutomatonPackage
import com.gowthamg.automaton.InvalidPackageException
import com.gowthamg.automaton.PluginImport
import kotlinx.coroutines.launch

private val MARGIN = 20.dp
private val GAP = 12.dp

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Explore", Modifier.padding(start = 4.dp)) },
                actions = {
                    TextButton(onClick = onBackup, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                        Icon(AutomatonIcons.Save, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                        Text("Backup", Modifier.padding(start = ButtonDefaults.IconSpacing))
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(Modifier.padding(innerPadding)) {
            // Large text needs the whole width
            val minWidth = if (LocalDensity.current.fontScale > 1.3f) 280.dp else 148.dp
            val columns = ((maxWidth - MARGIN * 2 + GAP) / (minWidth + GAP)).toInt().coerceAtLeast(1)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = MARGIN, end = MARGIN, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(GAP)
            ) {
                item(key = "import") {
                    InstallFrom(
                        enabled = !isImporting,
                        // Android doesn't know the .automaton type, so nothing can be filtered out
                        onChooseFile = { picker.launch(arrayOf("*/*")) },
                        onUseLink = { showLink = true }
                    )
                }
                // Not a lazy grid, which can't make the tiles in a row equally tall
                items(officialPlugins.chunked(columns), key = { it.first().info.id }) { row ->
                    Row(
                        modifier = Modifier.height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(GAP)
                    ) {
                        row.forEach { plugin ->
                            PluginTile(
                                plugin,
                                installedVersions[plugin.info.id],
                                onClick = { onOpen(plugin) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                item(key = "others") {
                    SecondaryText(
                        "Plugins made by other people are .automaton files. You can see what one is allowed to do before you install it."
                    )
                }
            }
            if (isImporting) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

/** Reads as a sentence, "Install from" and then the choices. */
@Composable
private fun InstallFrom(enabled: Boolean, onChooseFile: () -> Unit, onUseLink: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text("Install from", Modifier.padding(end = 4.dp))
        InstallButton("File", "Install from a file", AutomatonIcons.File, enabled, onChooseFile)
        InstallButton("Link", "Install from a link", AutomatonIcons.Link, enabled, onUseLink)
    }
}

@Composable
private fun InstallButton(label: String, description: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Text(
            label,
            Modifier
                .padding(start = ButtonDefaults.IconSpacing)
                .semantics { contentDescription = description }
        )
    }
}

/** In the colour of the trigger that starts the plugin. */
@Composable
private fun PluginTile(plugin: AutomatonPackage, installedVersion: Int?, onClick: () -> Unit, modifier: Modifier) {
    val trigger = plugin.triggers.first()
    val colors = trigger.colors
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.container, contentColor = colors.content),
        modifier = modifier
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TriggerIcon(trigger)
                if (installedVersion != null) {
                    Text(
                        if (plugin.info.version > installedVersion) "Update available" else "Installed",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(plugin.name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp))
            Text(
                plugin.info.run { summary.ifEmpty { description } },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LinkDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link to a plugin") },
        text = {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Link to the .automaton file") },
                placeholder = { Text("https://example.com/name.automaton") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(address) }, enabled = address.isNotBlank()) {
                Text("Open")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
