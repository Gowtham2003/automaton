package com.gowthamg.automaton.ui.settings

import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.plugin.Backup
import com.gowthamg.automaton.plugin.InvalidPackageException
import com.gowthamg.automaton.plugin.replacedBy
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.time.LocalDate

/** Saves all automations to a file, or adds the ones in such a file. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(triggerManager: TriggerManager, onRestored: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    var toRestore by remember { mutableStateOf<Backup?>(null) }

    fun attempt(action: suspend () -> Unit) {
        problem = null
        scope.launch {
            try {
                action()
            } catch (e: InvalidPackageException) {
                problem = e.message
            } catch (e: IOException) {
                problem = "Android couldn't open the file: ${e.message}"
            } catch (e: SecurityException) {
                problem = "Android couldn't open the file: ${e.message}"
            }
        }
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) attempt {
            val backup = triggerManager.createBackup()
            withContext(Dispatchers.IO) {
                val bytes = try {
                    backup.encode()
                } catch (e: InvalidPackageException) {
                    // The file picker has already made an empty file
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                    throw e
                }
                val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("no access")
                output.use { it.write(bytes) }
            }
            Toast.makeText(context, "Saved ${count(backup.automations.size)}", Toast.LENGTH_SHORT).show()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attempt {
            toRestore = withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("no access")
                input.use { Backup.read(it) }
            }
        }
    }

    toRestore?.let { backup ->
        RestoreDialog(
            backup = backup,
            current = triggerManager.automations,
            onConfirm = {
                toRestore = null
                attempt {
                    triggerManager.restore(backup)
                    Toast.makeText(context, "Restored ${count(backup.automations.size)}", Toast.LENGTH_SHORT).show()
                    onRestored()
                }
            },
            onDismiss = { toRestore = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup") },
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
            Text("Keep your routines in a file, in case you lose this phone, move to another one or reinstall Automaton.")
            SecondaryText(
                "It has your scripts, triggers, settings and what the scripts saved. Passwords and keys in " +
                    "settings are left out, so you'll enter those again. The file isn't encrypted, so keep it private."
            )
            Button(
                onClick = { saver.launch("automaton-backup-${LocalDate.now()}.json") },
                enabled = triggerManager.automations.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save a backup") }

            SectionTitle("Restore")
            SecondaryText("Adds the routines from a backup. Any that you have now and aren't in it stay as they are.")
            // Not every file app knows the type of a .json file
            OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("Choose a backup")
            }
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun RestoreDialog(backup: Backup, current: List<Automation>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val replaced = backup.automations.count { current.replacedBy(it) != null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (backup.automations.isEmpty()) "Nothing to restore" else "Restore ${count(backup.automations.size)}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Saved on ${DateFormat.getDateInstance(DateFormat.LONG).format(backup.createdAt)}.")
                if (backup.automations.isNotEmpty()) {
                    Text(backup.automations.joinToString { it.name }, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                if (replaced > 0) {
                    Text("You already have $replaced of them. The backup replaces your changes since then.")
                }
                if (backup.unreadable > 0) {
                    Text("${count(backup.unreadable)} can't be read by this version of Automaton and will be left out.")
                }
                Text("Only restore a backup you made yourself. Its scripts start running, with everything they were allowed to do.")
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = backup.automations.isNotEmpty()) { Text("Restore") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun count(automations: Int) = if (automations == 1) "1 routine" else "$automations routines"
