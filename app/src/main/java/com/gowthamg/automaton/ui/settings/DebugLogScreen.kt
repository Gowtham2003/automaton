package com.gowthamg.automaton.ui.settings

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.gowthamg.automaton.log.Logs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.TimeZone

/** Shows the debug log as it would be shared, and shares it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugLogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Off again every time the screen opens
    var withDetails by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()

    LaunchedEffect(withDetails) {
        // Until it is read, there is nothing to share that matches the switch
        text = null
        Logs.init(context)
        val log = withContext(Dispatchers.IO) { Logs.get()?.export(header(context), withDetails) }
        text = log
        // The newest is at the end
        list.scrollToItem(log?.lines()?.lastIndex ?: 0)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Debug log") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            Text("What Automaton did lately. Nothing is sent unless you share it.")
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(withDetails, role = Role.Switch) { withDetails = it }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Include links and output")
                    Text("May contain API keys or private text.", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = withDetails, onCheckedChange = null)
            }
            val lines = remember(text) { text?.trimEnd()?.lines().orEmpty() }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                items(lines) {
                    Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
            Button(
                onClick = {
                    val log = text ?: return@Button
                    scope.launch {
                        try {
                            share(context, log)
                        } catch (e: IOException) {
                            Toast.makeText(context, "The log couldn't be shared", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = text != null,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            ) { Text("Share") }
        }
    }
}

private fun header(context: Context): String {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    return "Automaton $version · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · " +
        TimeZone.getDefault().id
}

private suspend fun share(context: Context, log: String) {
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, "logs").apply { mkdirs() }.resolve("automaton-log.txt").apply { writeText(log) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.logs", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // What lets the share sheet show a preview of the file
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, null))
}
