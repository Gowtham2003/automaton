package com.gowthamg.automaton.ui.activity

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.gowthamg.automaton.model.EVENT_ROUTINE
import com.gowthamg.automaton.model.INTERVALS
import com.gowthamg.automaton.model.NO_OUTPUT
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.RunStats
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.durationText
import com.gowthamg.automaton.model.foldRepeats
import com.gowthamg.automaton.ui.action.duration
import com.gowthamg.automaton.ui.common.EmptyMessage
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.dayBounds
import com.gowthamg.automaton.ui.common.dayName
import com.gowthamg.automaton.ui.trigger.timeOfDay
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    runs: List<RunRecord>,
    /** Null shows every automation. */
    automationId: String?,
    onSelectAutomation: (String?) -> Unit,
    /** Automations that still exist, so their runs can lead to them. */
    existingIds: Set<String>,
    onOpenAutomation: (String) -> Unit
) {
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    // By its oldest run, which stays the same when new runs join
    var openFoldId by rememberSaveable { mutableStateOf<String?>(null) }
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
                            dayRuns.foldRepeats().forEach { fold ->
                                val isFold = fold.size > 1
                                val foldId = fold.last().id
                                val isOpen = openFoldId == foldId
                                if (isFold) item(key = "fold $foldId") {
                                    FoldRow(
                                        runs = fold,
                                        isOpen = isOpen,
                                        onClick = { openFoldId = if (isOpen) null else foldId },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                                if (!isFold || isOpen) items(fold, key = { it.id }) { run ->
                                    val expanded = expandedId == run.id
                                    Box(Modifier.animateItem()) {
                                        RunRow(
                                            run = run,
                                            time = timeOfDay(run.triggeredAt),
                                            expanded = expanded,
                                            onClick = { expandedId = if (expanded) null else run.id },
                                            modifier = Modifier.padding(start = if (isFold) 38.dp else 20.dp, end = 20.dp),
                                            // The fold above them already has both
                                            showName = !isFold,
                                            showOutput = !isFold,
                                            onOpenAutomation = if (run.automationId in existingIds) {
                                                { onOpenAutomation(run.automationId) }
                                            } else null
                                        )
                                    }
                                }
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

/** Several [runs] with the same result, newest first, in the space of one. */
@Composable
private fun FoldRow(runs: List<RunRecord>, isOpen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val newest = runs.first()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (isOpen) "Hide the runs" else "Show the runs", onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        RunBar(success = true, isSilent = newest.isSilent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    newest.automationName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (newest.isSilent) colors.onSurfaceVariant else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    timeOfDay(newest.triggeredAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            if (!newest.isSilent) Text(
                newest.shownOutput(whole = false),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${runs.size} runs since ${timeOfDay(runs.last().triggeredAt)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary
                )
                Icon(
                    if (isOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.primary
                )
            }
        }
    }
}

@Composable
private fun RunBar(success: Boolean, isSilent: Boolean = false) {
    Box(
        Modifier
            .width(4.dp)
            .fillMaxHeight()
            .background(
                MaterialTheme.colorScheme.run { if (isSilent) outlineVariant else if (success) primary else error },
                CircleShape
            )
    )
}

/** Only one line unless [whole]. Cutting off the others with maxLines would also cut the end of that one. */
private fun RunRecord.shownOutput(whole: Boolean): String = when {
    output.isBlank() -> NO_OUTPUT
    whole -> output
    // The colour and "Failed" already say it is an error
    else -> summaryLine.removePrefix("Error: ")
}

/**
 * One run, with its output; [expanded] shows all of it, when and why it ran, and a way to its
 * automation unless [onOpenAutomation] is null.
 */
@Composable
internal fun RunRow(
    run: RunRecord,
    time: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showName: Boolean = true,
    /** Whether to show the output before it is expanded. */
    showOutput: Boolean = true,
    onOpenAutomation: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val isQuiet = run.isSilent && !expanded
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .then(modifier)
            // One line, but still easy to tap
            .heightIn(min = 48.dp)
            .padding(vertical = if (isQuiet) 6.dp else 10.dp)
            .height(IntrinsicSize.Min)
            .animateContentSize(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RunBar(run.success, isSilent = run.isSilent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val result = if (run.success) "Ran" else "Failed"
                Text(
                    if (showName) run.automationName else result,
                    style = if (isQuiet) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
                    color = when {
                        isQuiet -> colors.onSurfaceVariant
                        showName || run.success -> colors.onSurface
                        else -> colors.error
                    },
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
            if (expanded || showOutput && !run.isSilent) Text(
                text = run.shownOutput(whole = expanded),
                // Only the whole output needs its columns to line up
                style = if (expanded) {
                    MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = when {
                    expanded -> colors.onSurfaceVariant
                    run.success -> colors.onSurface
                    else -> colors.error
                },
                maxLines = if (expanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (expanded) RunDetails(run)
            if (expanded && onOpenAutomation != null) {
                // Its text lines up with the details, without the button's own padding
                TextButton(onClick = onOpenAutomation, modifier = Modifier.offset(x = (-12).dp)) { Text("Open routine") }
            }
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
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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

/** In words, what the script gets as `atm.context.trigger.label`. */
internal fun startedBy(event: String, isDaily: Boolean): String = when (event) {
    Trigger.Manual.displayName -> "You"
    Trigger.Share.displayName -> "Something you shared"
    Trigger.PhoneStart.displayName -> "The phone starting"
    NFC_EVENT -> "An NFC tag"
    NOTIFICATION_EVENT -> "A notification"
    CALENDAR_EVENT -> "A calendar event"
    EVENT_ROUTINE -> "Another routine"
    in REPEAT_EVENTS -> "Repeat: ${event.replaceFirstChar { it.lowercase() }}"
    // The event itself always has a 24-hour time
    else -> if (isDaily) "Time of day" else event
}

private val NFC_EVENT = Trigger.Nfc("", "").displayName
private val NOTIFICATION_EVENT = Trigger.AppNotification("", "").displayName
private val CALENDAR_EVENT = Trigger.CalendarEvent().displayName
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
