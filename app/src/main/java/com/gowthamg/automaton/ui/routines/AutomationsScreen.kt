package com.gowthamg.automaton.ui.routines

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.access.anyRunsOnItsOwn
import com.gowthamg.automaton.access.neededAccess
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.ui.common.BootStart
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Idea
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.lastRun
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.nextAlarm
import com.gowthamg.automaton.ui.activity.timeAgo
import com.gowthamg.automaton.ui.common.AutomatonIcons
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SectionTitle
import com.gowthamg.automaton.ui.common.dayBounds
import com.gowthamg.automaton.ui.common.hint
import com.gowthamg.automaton.ui.common.timeOfDay
import com.gowthamg.automaton.ui.trigger.TriggerTile
import com.gowthamg.automaton.ui.trigger.sentence
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun AutomationsScreen(
    triggerManager: TriggerManager,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    bootStart: BootStart,
    onToggle: (Automation) -> Unit,
    onOpen: (Automation) -> Unit,
    onNewAutomation: () -> Unit,
    onIdea: (Idea) -> Unit,
    onOpenPlayground: () -> Unit,
    onBrowsePlugins: () -> Unit,
    onRestore: () -> Unit,
    onSettings: () -> Unit
) {
    val automations = triggerManager.automations
    val runs = triggerManager.runLogs
    val neededAccess = automations.neededAccess(missingAccess)
    val showBootHint = bootStart.isMissed && automations.anyRunsOnItsOwn()
    val tick by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            value = System.currentTimeMillis()
        }
    }
    // A run may be newer than the last minute tick
    val now = maxOf(tick, runs.firstOrNull()?.triggeredAt ?: 0)
    val list = homeList(automations, runs, missingAccess, now)
    // A single group needs no title, unless it says something is wrong
    val showTitles = list.size > 1 || HomeGroup.NEEDS_ATTENTION in list

    val density = LocalDensity.current
    val window = with(density) { LocalWindowInfo.current.containerSize.let { it.width.toDp() to it.height.toDp() } }
    val isWide = window.first > window.second
    val isLargeText = density.fontScale >= 1.3f

    Scaffold(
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
            item(key = "header") { Header(runs, now, hasRoutines = automations.isNotEmpty(), onSettings) }
            // In a wide window the button gets a column of its own, or it would cover a switch
            val besideButton = Modifier.padding(end = if (isWide) 72.dp else 0.dp)
            // While they load, neither the ideas nor a list: an idea could be tapped by mistake
            if (!triggerManager.isLoaded) return@LazyColumn
            if (automations.isEmpty()) {
                item(key = "empty") {
                    FirstRoutine(onIdea, onBrowsePlugins, onRestore, besideButton)
                }
            } else {
                if (showBootHint) {
                    item(key = "boot-hint") {
                        Box(besideButton) { BootHint(bootStart) }
                    }
                }
                if (neededAccess != null) {
                    item(key = "access-hint") {
                        Box(besideButton) {
                            AccessHint(neededAccess, isLargeText, onAllow = { onAllow(neededAccess) })
                        }
                    }
                }
                list.forEach { (group, routines) ->
                    if (showTitles) item(key = group) { GroupTitle(group.title) }
                    items(routines, key = { it.first.id }) { (automation, attention) ->
                        AutomationRow(
                            automation = automation,
                            group = group,
                            lastRun = runs.lastRun(automation.id),
                            attention = attention,
                            now = now,
                            isRunning = automation.id in triggerManager.runningIds,
                            onToggle = { onToggle(automation) },
                            onRun = { triggerManager.runNow(automation) },
                            onOpen = { onOpen(automation) },
                            // Shows where a routine goes when it no longer needs attention
                            modifier = Modifier.animateItem().then(besideButton)
                        )
                    }
                }
            }
        }
    }
}

/** The screen's title, with how today went. */
@Composable
private fun Header(runs: List<RunRecord>, now: Long, hasRoutines: Boolean, onSettings: () -> Unit) {
    val day = dayBounds(now)
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Routines", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            if (hasRoutines) SecondaryText(todaySummary(runs.filter { it.triggeredAt >= day.first && it.triggeredAt < day.last }))
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings")
        }
    }
}

private fun todaySummary(today: List<RunRecord>): String {
    val failed = today.count { !it.success }
    val count = if (today.size == 1) "1 run today" else "${today.size} runs today"
    return when {
        today.isEmpty() -> "Nothing has run today"
        failed == 0 -> "$count, none failed"
        failed == today.size && failed == 1 -> "1 run today, and it failed"
        else -> "$count, $failed failed"
    }
}

/** When a scheduled routine runs next. With conditions, whether it will run isn't known yet. [day] is null for today. */
internal fun nextRunText(automation: Automation, day: String?, time: String): String = listOfNotNull(
    if (automation.conditions == NO_CONDITIONS) "Next" else "Next check",
    day,
    "at $time"
).joinToString(" ")

@Composable
private fun nextRunLine(automation: Automation, now: Long): String? {
    val at = nextAlarm(automation.triggers, now) ?: return null
    val today = dayBounds(now)
    val day = when {
        at < today.last -> null
        at < dayBounds(today.last).last -> "tomorrow"
        // After a polar day or night it can be months away
        else -> "on " + SimpleDateFormat("d MMMM", LocalConfiguration.current.locales[0]).format(Date(at))
    }
    return nextRunText(automation, day, timeOfDay(at))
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

/** Why a routine needs attention, on its row. */
@Composable
private fun Attention.reason(): String = when (this) {
    is Attention.NeedsSetup -> "Needs setup: ${labels.joinToString()}"
    is Attention.NeedsAccess -> when (access) {
        Access.WIFI_NAMES -> "Needs location access to read Wi-Fi names"
        Access.BLUETOOTH -> "Needs access to nearby devices"
        Access.CALENDAR -> "Needs calendar access"
        Access.CALENDAR_EDIT -> "Needs access to change your calendar"
        Access.SMS -> "Needs SMS access"
        Access.READ_NOTIFICATIONS -> "Needs notification access"
        Access.DO_NOT_DISTURB -> "Needs Do Not Disturb access"
        Access.SYSTEM_SETTINGS -> "Needs permission to modify system settings"
        Access.DISPLAY_OVER_APPS -> "Needs permission to display over other apps"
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
    group: HomeGroup,
    lastRun: RunRecord?,
    attention: Attention?,
    now: Long,
    isRunning: Boolean,
    onToggle: () -> Unit,
    onRun: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val quiet = colors.onSurfaceVariant
    val byHand = group == HomeGroup.WHEN_YOU_START_IT
    // The group's title already says it
    val isOnlyManual = byHand && automation.triggers.all { it is Trigger.Manual }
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
            @Composable
            fun Line(text: String, color: Color = quiet) =
                Text(text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 3, overflow = TextOverflow.Ellipsis)

            if (!isOnlyManual) {
                Line(automation.triggers.sentence() + if (automation.conditions == NO_CONDITIONS) "" else ", with conditions")
            }
            val next = if (group == HomeGroup.ON_A_SCHEDULE) nextRunLine(automation, now) else null
            val ran = lastRun?.let { "${if (it.success) "Ran" else "Failed"} ${timeAgo(it.triggeredAt)}" }
            when {
                attention != null -> Line(attention.reason(), colors.error)
                isRunning -> Line("Running…", colors.primary)
                next != null -> Line(next, colors.primary)
                ran != null -> Line(ran, if (lastRun.success) quiet else colors.error)
                isOnlyManual -> Line("Not run yet")
            }
        }
        // A routine started by hand is turned off on its page. Sharing needs something shared to it
        if (!byHand) {
            Switch(
                checked = automation.enabled,
                onCheckedChange = { onToggle() },
                modifier = Modifier.semantics { contentDescription = automation.name }
            )
        } else if (Trigger.Manual in automation.triggers) {
            FilledTonalIconButton(onClick = onRun, enabled = !isRunning) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Run ${automation.name}")
            }
        }
    }
}

@Composable
private fun BootHint(bootStart: BootStart) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                "Your phone didn't start Automaton after restarting, so routines couldn't run until you opened " +
                    "it. Look for “Autostart” or “Auto launch” in this app's settings.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 8.dp)
            )
            Row(Modifier.align(Alignment.End)) {
                TextButton(onClick = bootStart.onDismiss) { Text("Dismiss") }
                TextButton(onClick = bootStart.onOpen) { Text("Open settings") }
            }
        }
    }
}
