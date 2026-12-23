package com.gowthamg.automaton.ui

import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.INTERVALS
import com.gowthamg.automaton.RunRecord
import com.gowthamg.automaton.RunStats
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.durationText
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    runs: List<RunRecord>,
    /** Null shows every automation. */
    automationId: String?,
    onSelectAutomation: (String?) -> Unit
) {
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var failedOnly by rememberSaveable { mutableStateOf(false) }
    val selected = runs.filter { automationId == null || it.automationId == automationId }
    // They are kept in the order they ended, which differs if a long run overlaps others
    val shown = selected.filter { !(failedOnly && it.success) }.sortedByDescending { it.triggeredAt }

    Scaffold(topBar = { TopAppBar(title = { Text("Activity", Modifier.padding(start = 4.dp)) }) }) { innerPadding ->
        if (runs.isEmpty()) {
            EmptyMessage(
                "No runs yet",
                "Each time a routine runs, you can see here what it did.",
                Modifier.padding(innerPadding)
            )
        } else {
            Column(Modifier.padding(innerPadding)) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AutomationFilter(runs, automationId, onSelectAutomation, Modifier.weight(1f, fill = false))
                    FilterChip(
                        selected = failedOnly,
                        onClick = { failedOnly = !failedOnly },
                        label = { Text("Failed only") }
                    )
                }
                if (selected.isNotEmpty()) {
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) { SecondaryText(RunStats(selected).summary()) }
                }
                if (shown.isEmpty()) {
                    EmptyMessage("No matching runs", "Change the filters to see more.")
                } else {
                    val days = shown.groupBy { dayBounds(it.triggeredAt).first }
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                        days.forEach { (day, dayRuns) ->
                            item(key = day) {
                                Text(
                                    dayName(day),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp)
                                )
                            }
                            items(dayRuns, key = { it.id }) { run ->
                                val expanded = expandedId == run.id
                                RunRow(
                                    run = run,
                                    time = timeOfDay(run.triggeredAt),
                                    expanded = expanded,
                                    onClick = { expandedId = if (expanded) null else run.id },
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutomationFilter(
    runs: List<RunRecord>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    // Runs are newest first, so this uses each automation's latest name
    val names = runs.distinctBy { it.automationId }.associate { it.automationId to it.automationName }

    Box(modifier) {
        FilterChip(
            selected = selectedId != null,
            onClick = { expanded = true },
            label = {
                Text(
                    if (selectedId == null) "All routines" else names[selectedId] ?: "No runs",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("All routines") }, onClick = { onSelect(null); expanded = false })
            names.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); expanded = false })
            }
        }
    }
}

/** For example "42 runs, 3 failed, usually 1.2 s". */
internal fun RunStats.summary(): String = listOfNotNull(
    if (count == 1) "1 run" else "$count runs",
    if (failed == 0) "none failed" else "$failed failed",
    usualDurationMs?.let { "usually ${durationText(it)}" }
).joinToString()

/** One run, with its output; [expanded] shows all of it, and when and why it ran. */
@Composable
internal fun RunRow(
    run: RunRecord,
    time: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showName: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .then(modifier)
            .padding(vertical = 10.dp)
            .height(IntrinsicSize.Min)
            .animateContentSize(),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(if (run.success) colors.primary else colors.error, CircleShape)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val result = if (run.success) "Ran" else "Failed"
                Text(
                    if (showName) run.automationName else result,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (showName || run.success) colors.onSurface else colors.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (showName && !run.success) {
                    Text(result, style = MaterialTheme.typography.labelLarge, color = colors.error)
                }
                Text(
                    time,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 40.dp)
                )
            }
            Text(
                // Cutting off the other lines with maxLines would also cut the end of the first one
                text = run.output.ifBlank { "(no output)" }.let { if (expanded) it else it.trimStart().lineSequence().first() },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (expanded) RunDetails(run)
        }
    }
}

@Composable
private fun RunDetails(run: RunRecord) {
    val duration = run.durationMs
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        run.event?.let { DetailRow("Started by", startedBy(it, isDaily = run.scheduledAt != null)) }
        run.scheduledAt?.let { DetailRow("Set for", exactTime(it)) }
        if (duration == null) {
            // Older runs only have the time they ended
            DetailRow("Finished", exactTime(run.finishedAt))
        } else {
            val late = run.lateMs?.takeIf { it >= NOTABLE_DELAY_MS }?.let { " (${durationText(it)} late)" }.orEmpty()
            DetailRow("Started", exactTime(run.triggeredAt) + late)
            DetailRow("Finished", exactTime(run.finishedAt))
            DetailRow("Took", durationText(duration))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

/** Alarms always arrive a moment late, which isn't worth mentioning. */
internal const val NOTABLE_DELAY_MS = 60_000L

/** In words, what the script gets as `context.event`. */
internal fun startedBy(event: String, isDaily: Boolean): String = when (event) {
    Trigger.Manual.displayName -> "You"
    Trigger.Share.displayName -> "Something you shared"
    Trigger.PhoneStart.displayName -> "The phone starting"
    NFC_EVENT -> "An NFC tag"
    NOTIFICATION_EVENT -> "A notification"
    in REPEAT_EVENTS -> "Repeat: ${event.replaceFirstChar { it.lowercase() }}"
    // The event itself always has a 24-hour time
    else -> if (isDaily) "Time of day" else event
}

private val NFC_EVENT = Trigger.Nfc("", "").displayName
private val NOTIFICATION_EVENT = Trigger.AppNotification("", "").displayName
private val REPEAT_EVENTS = INTERVALS.map { Trigger.Interval(it).displayName }

/** With seconds, and like [timeOfDay] in the phone's 12 or 24 hour setting. */
@Composable
private fun exactTime(epochMs: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(LocalContext.current)) "Hms" else "hms"
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(epochMs))
}

internal fun timeAgo(epochMs: Long): String {
    val diff = System.currentTimeMillis() - epochMs
    return when {
        diff < 60_000L      -> "just now"
        diff < 3_600_000L   -> "${diff / 60_000} min ago"
        diff < 86_400_000L  -> "${diff / 3_600_000} hr ago"
        diff < 172_800_000L -> "1 day ago"
        else                -> "${diff / 86_400_000} days ago"
    }
}
