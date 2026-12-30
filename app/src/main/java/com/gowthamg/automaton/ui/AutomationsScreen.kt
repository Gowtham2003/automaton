package com.gowthamg.automaton.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Access
import com.gowthamg.automaton.Attention
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.NO_CONDITIONS
import com.gowthamg.automaton.RunRecord
import com.gowthamg.automaton.TriggerManager
import com.gowthamg.automaton.homeList
import com.gowthamg.automaton.neededAccess
import com.gowthamg.automaton.ui.theme.LocalPanelColors

@Composable
fun AutomationsScreen(
    triggerManager: TriggerManager,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onToggle: (Automation) -> Unit,
    onOpen: (Automation) -> Unit,
    onNewAutomation: () -> Unit,
    onOpenPlayground: () -> Unit,
    onBrowsePlugins: () -> Unit,
    onRestore: () -> Unit,
    onSettings: () -> Unit
) {
    val automations = triggerManager.automations
    val neededAccess = automations.neededAccess(missingAccess)
    val list = homeList(automations, triggerManager.runLogs, missingAccess)
    val hasAttention = list.needAttention.isNotEmpty()

    val density = LocalDensity.current
    val window = with(density) { LocalWindowInfo.current.containerSize.let { it.width.toDp() to it.height.toDp() } }
    val isWide = window.first > window.second
    val isShort = window.second < 500.dp
    val isLargeText = density.fontScale >= 1.3f
    // Held at the top, the panel would leave no room for the routines
    val panelScrolls = isShort || isLargeText
    val panel: @Composable () -> Unit = {
        TodayPanel(
            automations,
            triggerManager.runLogs,
            belowStatusBar = panelScrolls,
            onSettings = onSettings,
            traceHeight = when {
                isShort || density.fontScale >= 1.5f -> null
                hasAttention -> 64.dp
                else -> 96.dp
            }
        )
    }

    LightStatusBarIcons()
    Scaffold(
        topBar = {
            if (panelScrolls) {
                // Stays behind the status bar while the panel scrolls away under it
                Box(Modifier.fillMaxWidth().background(LocalPanelColors.current.background).statusBarsPadding())
            } else {
                panel()
            }
        },
        floatingActionButton = {
            AddButton(isSmall = isWide || isLargeText, onBrowsePlugins, onNewAutomation, onOpenPlayground)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            // Leaves room to scroll the last switch out from under the Add button
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            if (panelScrolls) item(key = "panel") { panel() }
            // In a wide window the button gets a column of its own, or it would cover a switch
            val besideButton = Modifier.padding(end = if (isWide) 72.dp else 0.dp)
            if (automations.isEmpty()) {
                item(key = "empty") {
                    EmptyMessage(
                        "No routines yet",
                        "Install a ready-made one, or tap Add to make your own.",
                        if (panelScrolls) Modifier else Modifier.fillParentMaxSize()
                    ) {
                        Button(onClick = onBrowsePlugins) { Text("Browse plugins") }
                        TextButton(onClick = onRestore) { Text("Restore a backup") }
                    }
                }
            } else {
                item(key = "space") { Spacer(Modifier.height(12.dp)) }
                if (neededAccess != null) {
                    item(key = "access-hint") {
                        Box(besideButton) {
                            AccessHint(neededAccess, isLargeText, onAllow = { onAllow(neededAccess) })
                        }
                    }
                }
                fun rows(routines: List<Pair<Automation, Attention?>>) =
                    items(routines, key = { it.first.id }) { (automation, attention) ->
                        AutomationRow(
                            automation = automation,
                            lastRun = triggerManager.runLogs.firstOrNull { it.automationId == automation.id },
                            attention = attention,
                            onToggle = { onToggle(automation) },
                            onOpen = { onOpen(automation) },
                            // Shows where a routine goes when it no longer needs attention
                            modifier = Modifier.animateItem().then(besideButton)
                        )
                    }
                if (hasAttention) item(key = "attention-title") { GroupTitle("Needs attention") }
                rows(list.needAttention)
                if (hasAttention && list.others.isNotEmpty()) {
                    item(key = "others-title") { GroupTitle("Other routines") }
                }
                rows(list.others.map { it to null })
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Box(Modifier.padding(horizontal = 20.dp)) { SectionTitle(text) }
}

@Composable
private fun AddButton(
    isSmall: Boolean,
    onBrowsePlugins: () -> Unit,
    onNewAutomation: () -> Unit,
    onOpenPlayground: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ExtendedFloatingActionButton(
            onClick = { expanded = true },
            expanded = !isSmall,
            // The button hides its text from screen readers
            icon = { Icon(Icons.Filled.Add, contentDescription = "Add") },
            text = { Text("Add", style = MaterialTheme.typography.titleMedium) },
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Browse plugins") },
                leadingIcon = { Icon(AutomatonIcons.Plugin, contentDescription = null) },
                onClick = { expanded = false; onBrowsePlugins() }
            )
            DropdownMenuItem(
                text = { Text("Make a routine") },
                leadingIcon = { Icon(AutomatonIcons.Bolt, contentDescription = null) },
                onClick = { expanded = false; onNewAutomation() }
            )
            DropdownMenuItem(
                text = { Text("Try a script in the Playground") },
                leadingIcon = { Icon(AutomatonIcons.Activity, contentDescription = null) },
                onClick = { expanded = false; onOpenPlayground() }
            )
        }
    }
}

@Composable
private fun AccessHint(access: Access, isLargeText: Boolean, onAllow: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
    ) {
        val padding = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
        val text: @Composable (Modifier) -> Unit = {
            Text(access.hint(), style = MaterialTheme.typography.bodyMedium, modifier = it)
        }
        val button: @Composable (Modifier) -> Unit = {
            TextButton(onClick = onAllow, modifier = it) { Text("Allow") }
        }
        // Beside large text, the button would leave it a few words a line
        if (isLargeText) {
            Column(padding) {
                text(Modifier.padding(end = 8.dp))
                button(Modifier.align(Alignment.End))
            }
        } else {
            Row(padding, verticalAlignment = Alignment.CenterVertically) {
                text(Modifier.weight(1f))
                button(Modifier)
            }
        }
    }
}

internal fun Access.hint(): String = when (this) {
    Access.BACKGROUND -> "Android may stop your routines until you let Automaton run in the background."
    Access.WIFI_NAMES -> "To recognise a Wi-Fi network by name, Android needs location switched on and " +
        "allowed all the time. Automaton only reads the network's name."
    Access.BLUETOOTH -> "To notice your Bluetooth devices, Automaton needs access to nearby devices."
    Access.READ_NOTIFICATIONS -> "To notice other apps' notifications or see what's playing, Automaton needs " +
        "notification access. It only looks while a routine needs it."
    Access.DO_NOT_DISTURB -> "To silence your phone, Automaton needs Do Not Disturb access. Choose Automaton in " +
        "the list that opens."
    Access.SYSTEM_SETTINGS -> "To change the screen's brightness or timeout, Automaton needs permission to " +
        "modify system settings."
    Access.EXACT_ALARMS -> "Daily routines may run late until you allow exact alarms."
    Access.NOTIFICATIONS -> "Your routines can't show notifications until you allow them."
}

/** Why a routine needs attention, on its row. */
@Composable
private fun Attention.reason(): String = when (this) {
    is Attention.NeedsSetup -> "Needs setup: ${labels.joinToString()}"
    is Attention.NeedsAccess -> when (access) {
        Access.WIFI_NAMES -> "Needs location access to read Wi-Fi names"
        Access.BLUETOOTH -> "Needs access to nearby devices"
        Access.READ_NOTIFICATIONS -> "Needs notification access"
        Access.DO_NOT_DISTURB -> "Needs Do Not Disturb access"
        Access.SYSTEM_SETTINGS -> "Needs permission to modify system settings"
        Access.EXACT_ALARMS -> "May run late until you allow exact alarms"
        Access.NOTIFICATIONS -> "Can't show notifications until you allow them"
        Access.BACKGROUND -> "Needs to run in the background"
    }
    is Attention.Failed -> {
        val error = run.summaryLine.removePrefix("Error: ")
        "Failed ${timeAgo(run.triggeredAt)}" + if (error.isEmpty()) "" else ": $error"
    }
}

@Composable
private fun AutomationRow(
    automation: Automation,
    lastRun: RunRecord?,
    attention: Attention?,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TriggerTile(automation.triggers.first(), active = automation.enabled)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                automation.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                automation.triggers.sentence() + if (automation.conditions == NO_CONDITIONS) "" else ", with conditions",
                style = MaterialTheme.typography.bodyMedium,
                color = quiet,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (attention != null) {
                Text(
                    attention.reason(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (lastRun != null) {
                Text(
                    text = "${if (lastRun.success) "Ran" else "Failed"} ${timeAgo(lastRun.triggeredAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (lastRun.success) quiet else MaterialTheme.colorScheme.error
                )
            }
        }
        Switch(
            checked = automation.enabled,
            onCheckedChange = { onToggle() },
            modifier = Modifier.semantics { contentDescription = automation.name }
        )
    }
}
