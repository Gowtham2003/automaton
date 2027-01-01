package com.gowthamg.automaton.ui.trigger

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.phone.appLabel
import com.gowthamg.automaton.ui.common.SecondaryText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [showProblem] once the user tried to save without choosing anything. */
@Composable
internal fun NotificationFields(
    trigger: Trigger.AppNotification,
    showProblem: Boolean,
    onChange: (Trigger.AppNotification) -> Unit
) {
    var isChoosing by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { isChoosing = true }) {
        Text(if (trigger.app.isEmpty()) "From any app" else "From ${appName(trigger.app)}")
    }
    OutlinedTextField(
        value = trigger.words,
        onValueChange = { onChange(trigger.copy(words = it)) },
        label = { Text("Contains") },
        placeholder = { Text("Any text") },
        supportingText = { Text("A name or words in the title or text. Capitals don't matter.") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (showProblem && !trigger.isChosen) {
        Text(
            "Choose an app or enter some words, or it would run for every notification",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
    SecondaryText("Android needs notification access for this, which you can allow after saving. Newer versions hide one-time codes from Automaton.")

    if (isChoosing) {
        AppDialog(
            allowAny = true,
            onChoose = { isChoosing = false; onChange(trigger.copy(app = it)) },
            onDismiss = { isChoosing = false }
        )
    }
}

/** The app's name, or its package name if it isn't installed. */
@Composable
internal fun appName(packageName: String): String {
    val context = LocalContext.current
    return remember(packageName) { context.appLabel(packageName) ?: packageName }
}

/** With [allowAny], the package name can be empty for any app. */
@Composable
internal fun AppDialog(allowAny: Boolean, onChoose: (packageName: String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.IO) { context.launcherApps() }
    }
    var search by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose an app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val found = apps?.filter { (_, name) -> name.contains(search.trim(), ignoreCase = true) }
                if (found == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (allowAny && search.isBlank()) item { AppRow("Any app") { onChoose("") } }
                    items(found.orEmpty(), key = { it.first }) { (packageName, name) ->
                        AppRow(name) { onChoose(packageName) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AppRow(name: String, onClick: () -> Unit) {
    Text(
        name,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp)
    )
}

/** Package names and names of the apps with an icon, by name, without Automaton itself. */
private fun Context.launcherApps(): List<Pair<String, String>> = packageManager
    .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    .map { it.activityInfo.packageName }.distinct().filter { it != packageName }
    .map { it to (appLabel(it) ?: it) }
    .sortedBy { it.second.lowercase() }
