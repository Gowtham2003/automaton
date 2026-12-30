package com.gowthamg.automaton.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.JsBridge
import com.gowthamg.automaton.ui.theme.LocalPanelColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaygroundScreen(
    code: String,
    onCodeChange: (String) -> Unit,
    output: List<JsBridge.OutputLine>,
    isRunning: Boolean,
    onRun: () -> Unit,
    onSaveAsAutomation: () -> Unit,
    onBack: () -> Unit
) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showExamples by rememberSaveable { mutableStateOf(false) }
    var hasRun by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    var exampleToConfirm by remember { mutableStateOf<ScriptExample?>(null) }

    if (showHelp) ScriptHelpSheet(onDismiss = { showHelp = false })
    if (showExamples) {
        ScriptExamplesSheet(
            onSelect = { example ->
                showExamples = false
                // Only code the user wrote is worth asking about
                if (code.isBlank() || SCRIPT_EXAMPLES.any { it.code == code }) onCodeChange(example.code)
                else exampleToConfirm = example
            },
            onDismiss = { showExamples = false }
        )
    }
    exampleToConfirm?.let { example ->
        AlertDialog(
            onDismissRequest = { exampleToConfirm = null },
            title = { Text("Replace your code?") },
            text = { Text("The code in the Playground will be replaced with \"${example.title}\".") },
            confirmButton = {
                TextButton(onClick = { exampleToConfirm = null; onCodeChange(example.code) }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { exampleToConfirm = null }) { Text("Cancel") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Playground", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { showExamples = true }) { Text("Examples") }
                    TextButton(onClick = { showHelp = true }) { Text("Help") }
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
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CodeField(code, onCodeChange)
                if (output.isNotEmpty()) Output(output, scrollTo = hasRun && !isRunning)
            }
            if (isRunning) LinearProgressIndicator(Modifier.fillMaxWidth())
            // Outside of what scrolls, so that it stays above the keyboard
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .height(IntrinsicSize.Min)
            ) {
                FilledTonalButton(
                    onClick = onSaveAsAutomation,
                    enabled = code.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text("Save as routine", textAlign = TextAlign.Center)
                }
                Button(
                    onClick = {
                        hasRun = true
                        // Makes room for the output
                        keyboard?.hide()
                        onRun()
                    },
                    enabled = !isRunning,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(if (isRunning) "Running…" else "Run")
                }
            }
        }
    }
}

/** [scrollTo] is true once a run on this screen has finished. */
@Composable
private fun Output(output: List<JsBridge.OutputLine>, scrollTo: Boolean) {
    val intoView = remember { BringIntoViewRequester() }
    LaunchedEffect(scrollTo, output) { if (scrollTo) intoView.bringIntoView() }
    Column(
        modifier = Modifier.bringIntoViewRequester(intoView),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionTitle("Output")
        OutputPanel(output)
    }
}

/** What a script printed, with its errors in another colour. */
@Composable
internal fun OutputPanel(output: List<JsBridge.OutputLine>) {
    val panel = LocalPanelColors.current
    SelectionContainer(
        Modifier
            .fillMaxWidth()
            .background(panel.background, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                output.forEachIndexed { i, line ->
                    if (i > 0) append('\n')
                    if (line.isError) withStyle(SpanStyle(color = panel.failure)) { append(line.text) }
                    else append(line.text)
                }
            },
            color = panel.content,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
        )
    }
}
