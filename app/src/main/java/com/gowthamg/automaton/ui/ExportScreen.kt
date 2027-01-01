package com.gowthamg.automaton.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.InvalidPackageException
import com.gowthamg.automaton.Permission
import com.gowthamg.automaton.Permissions
import com.gowthamg.automaton.PluginInfo
import com.gowthamg.automaton.AutomatonPackage
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.suggestPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Describes an automation and saves it as an `.automaton` file that others can install. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(automation: Automation, onExported: (PluginInfo) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val previous = automation.exportedAs
    val suggested = remember { automation.permissions ?: suggestPermissions(automation.script) }
    val fileName = remember {
        automation.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "routine" }
    }

    var id by rememberSaveable { mutableStateOf(previous?.id.orEmpty()) }
    var version by rememberSaveable { mutableStateOf(((previous?.version ?: 0) + 1).toString()) }
    var author by rememberSaveable { mutableStateOf(previous?.author.orEmpty()) }
    var summary by rememberSaveable { mutableStateOf(previous?.summary.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(previous?.description.orEmpty()) }
    var hosts by rememberSaveable { mutableStateOf(suggested.network.joinToString("\n")) }
    var granted by rememberSaveable {
        val reads = automation.triggers.any { it is Trigger.AppNotification }
        var needed = suggested.granted
        if (reads) needed = needed + Permission.READ_NOTIFICATIONS
        if (automation.usesCalendar) needed = needed + Permission.CALENDAR
        mutableStateOf(needed)
    }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }

    fun info() = PluginInfo(
        id = id.trim(),
        version = version.trim().toIntOrNull() ?: 0,
        description = description.trim(),
        author = author.trim(),
        license = previous?.license.orEmpty(),
        homepage = previous?.homepage.orEmpty(),
        summary = summary.trim()
    )

    /** Null, with [problem] set, if something in the form is wrong. */
    fun build(): ByteArray? = try {
        val network = hosts.split(Regex("[\\s,]+")).filter { it.isNotEmpty() }.toSet()
        val permissions = Permissions(network, granted)
        AutomatonPackage.write(automation, info(), permissions).also { problem = null }
    } catch (e: InvalidPackageException) {
        problem = e.message
        null
    }

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val bytes = if (uri != null) build() else null
        if (uri != null && bytes != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("no access")
                    output.use { it.write(bytes) }
                }
                Toast.makeText(context, "Exported", Toast.LENGTH_SHORT).show()
                onExported(info())
            } catch (e: IOException) {
                problem = "The file couldn't be saved: ${e.message}"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Export as plugin") },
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
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondaryText(
                "Makes an .automaton file of \"${automation.name}\" that other people can install. " +
                    "It includes the script, so check that there are no passwords or keys in it."
            )
            OutlinedTextField(
                value = summary,
                onValueChange = { summary = it },
                label = { Text("In a few words (optional)") },
                placeholder = { Text("Tells you if rain is likely") },
                supportingText = { Text("${summary.trim().length} of ${AutomatonPackage.MAX_SUMMARY_LENGTH} characters") },
                isError = summary.trim().length > AutomatonPackage.MAX_SUMMARY_LENGTH,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("What it does") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = author,
                onValueChange = { author = it },
                label = { Text("Your name (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = id,
                onValueChange = { id = it },
                label = { Text("Plugin ID") },
                placeholder = { Text("io.github.yourname.$fileName") },
                supportingText = { Text("Must be unique. Keep it the same in later versions, so people can update.") },
                isError = problem?.startsWith("\"id\"") == true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = version,
                onValueChange = { version = it },
                label = { Text("Version") },
                supportingText = { Text("A whole number, higher than the last one you shared.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Allowed to")
            SecondaryText("Filled in from your script. For everyone who installs it, anything not listed here is blocked.")
            OutlinedTextField(
                value = hosts,
                onValueChange = { hosts = it },
                label = { Text("Websites it connects to") },
                placeholder = { Text("api.example.com") },
                modifier = Modifier.fillMaxWidth()
            )
            @Composable
            fun PermissionSwitch(label: String, permission: Permission) =
                SwitchRow(label, permission in granted) { on ->
                    granted = if (on) granted + permission else granted - permission
                }
            PermissionSwitch("Show notifications", Permission.NOTIFY)
            PermissionSwitch("Read the battery, network, sound and screen settings", Permission.DEVICE_INFO)
            PermissionSwitch("See the name of your Wi-Fi network", Permission.WIFI_NAME)
            PermissionSwitch("Ring an alarm, speak, control media, change the volume and silence the phone", Permission.SOUND)
            PermissionSwitch("Open apps and any website", Permission.OPEN)
            PermissionSwitch("Copy text", Permission.CLIPBOARD)
            PermissionSwitch("Read the notifications that start it", Permission.READ_NOTIFICATIONS)
            PermissionSwitch("Read your calendar events", Permission.CALENDAR)
            PermissionSwitch("Add events to your calendar", Permission.CALENDAR_ADD)
            PermissionSwitch("See what's playing", Permission.NOW_PLAYING)
            PermissionSwitch("Change the screen's brightness and timeout", Permission.DISPLAY)
            PermissionSwitch("Replace the wallpaper", Permission.WALLPAPER)

            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { if (build() != null) saver.launch("$fileName.automaton") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Export")
            }
        }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
