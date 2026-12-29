package com.gowthamg.automaton.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Access
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.NO_CONDITIONS
import com.gowthamg.automaton.RunRecord
import com.gowthamg.automaton.Skip
import com.gowthamg.automaton.SkipReason
import com.gowthamg.automaton.durationText
import com.gowthamg.automaton.missingSettings
import com.gowthamg.automaton.neededAccess
import com.gowthamg.automaton.nextAlarm
import com.gowthamg.automaton.skipToShow
import java.text.SimpleDateFormat
import java.util.Date

/** Whether a routine is on, what keeps it from working, Run now, and what happened last. */
@Composable
internal fun StatusCard(
    automation: Automation,
    latest: RunRecord?,
    skip: Skip?,
    isRunning: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onToggle: () -> Unit,
    onRunNow: () -> Unit,
    onSetUp: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val missingSettings = automation.missingSettings()
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (automation.enabled) colors.primaryContainer else colors.surfaceContainerHighest
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .toggleable(automation.enabled, role = Role.Switch) { onToggle() }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (automation.enabled) "On" else "Off", style = MaterialTheme.typography.headlineSmall)
                if (automation.enabled) {
                    nextAlarm(automation.triggers, System.currentTimeMillis())?.let {
                        // A polar day or night can put it months away, where a weekday wouldn't say which
                        val isSoon = it - System.currentTimeMillis() < 6 * 86_400_000L
                        val time = "${if (isSoon) weekday(it) else date(it)} at ${timeOfDay(it)}"
                        // Whether the conditions will be met then isn't known yet
                        Text(if (automation.conditions == NO_CONDITIONS) "Next run: $time" else "Next check: $time")
                    }
                }
            }
            Switch(checked = automation.enabled, onCheckedChange = null)
        }
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            listOf(automation).neededAccess(missingAccess)?.let { access ->
                Problem(access.hint(), "Allow") { onAllow(access) }
            }
            if (missingSettings.isEmpty()) {
                Button(onClick = onRunNow, enabled = !isRunning, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text(if (isRunning) "Running…" else "Run now", Modifier.padding(start = 8.dp))
                }
            } else {
                Problem("Needs setup: ${missingSettings.joinToString { it.label }}", "Set up", onSetUp)
            }
            LastEvent(latest, skipToShow(skip, latest))
        }
    }
}

@Composable
private fun Problem(text: String, action: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // The action goes below, so that the text has the card's whole width
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            TextButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) { Text(action) }
        }
    }
}

/** On a plain background, so that a failed run stays readable on the card's colour. */
@Composable
private fun LastEvent(latest: RunRecord?, skip: Skip?) {
    Surface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            if (skip != null) {
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text("Skipped ${timeAgo(skip.at)}", style = MaterialTheme.typography.titleSmall)
                    SecondaryText(skip.reason.text())
                }
            }
            if (latest != null) {
                var expanded by rememberSaveable(latest.id) { mutableStateOf(false) }
                RunRow(
                    run = latest,
                    time = timeAgo(latest.triggeredAt),
                    expanded = expanded,
                    onClick = { expanded = !expanded },
                    showName = false
                )
                // Expanded, the run says it itself
                latest.lateMs?.takeIf { it >= NOTABLE_DELAY_MS && !expanded }?.let {
                    SecondaryText("Ran ${durationText(it)} late")
                }
            } else if (skip == null) {
                Column(Modifier.padding(vertical = 10.dp)) { SecondaryText("Not run yet") }
            }
        }
    }
}

@Composable
private fun SkipReason.text(): String = when (this) {
    is SkipReason.NotMet -> "Only if ${condition.sentence()}"
    SkipReason.StillRunning -> "The last run was still going"
    SkipReason.QueueFull -> "Too many runs were already waiting"
    SkipReason.NotStarted -> "Android didn't let Automaton start. Letting it run in the background fixes this."
}

@Composable
private fun date(epochMs: Long): String =
    SimpleDateFormat("d MMMM", LocalConfiguration.current.locales[0]).format(Date(epochMs))

@Composable
private fun weekday(epochMs: Long): String =
    SimpleDateFormat("EEEE", LocalConfiguration.current.locales[0]).format(Date(epochMs))
