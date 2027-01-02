package com.gowthamg.automaton.ui.routines

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.access.neededAccess
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.RunRecord
import com.gowthamg.automaton.model.Skip
import com.gowthamg.automaton.model.SkipReason
import com.gowthamg.automaton.model.canEnd
import com.gowthamg.automaton.model.missingSetup
import com.gowthamg.automaton.model.nextAlarm
import com.gowthamg.automaton.model.putBackLine
import com.gowthamg.automaton.model.skipToShow
import com.gowthamg.automaton.store.startKey
import com.gowthamg.automaton.ui.activity.timeAgo
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.dayBounds
import com.gowthamg.automaton.ui.common.hint
import com.gowthamg.automaton.ui.common.timeOfDay
import com.gowthamg.automaton.ui.condition.sentence
import com.gowthamg.automaton.ui.trigger.sentence
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/**
 * Under a routine's name: when it runs next, then whatever keeps it from working, a failed last run
 * and a skip.
 */
@Composable
internal fun RoutineStatus(
    automation: Automation,
    latest: RunRecord?,
    skip: Skip?,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onSetUp: () -> Unit,
    held: Held,
    onPutBack: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!automation.enabled) SecondaryText("Turned off") else nextLine(automation)?.let { SecondaryText(it) }
        listOf(automation).neededAccess(missingAccess)?.let { access ->
            Problem(access.hint(), "Allow") { onAllow(access) }
        }
        val missing = automation.missingSetup()
        if (missing.isNotEmpty()) Problem("Needs setup: ${missing.joinToString()}", "Set up", onSetUp)
        if (automation.enabled && latest?.success == false) {
            val error = latest.summaryLine.removePrefix("Error: ")
            Problem("Failed ${timeAgo(latest.triggeredAt)}" + if (error.isEmpty()) "" else ": $error")
        }
        PutBackStatus(automation, held, onPutBack)
        skipToShow(skip, latest)?.let {
            Column {
                Text("Skipped ${timeAgo(it.at)}", style = MaterialTheme.typography.titleSmall)
                SecondaryText(it.reason.text())
            }
        }
    }
}

/** What the routine holds and how it gets put back, and which of its runs don't put anything back. */
@Composable
private fun PutBackStatus(automation: Automation, held: Held, onPutBack: () -> Unit) {
    val holds = held.settings.values.any { record -> record.holders.any { it.routine == automation.id } }
    if (holds) {
        val keys = held.starts[automation.id].orEmpty().keys
        val isPending = held.isPending(automation.id)
        val context = LocalContext.current
        val line = putBackLine(automation.triggers.filter { startKey(it) in keys }, isPending) { hour, minute ->
            val time = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }
            DateFormat.getTimeFormat(context).format(time.time)
        }
        if (isPending) Problem(line, "Put back now", onPutBack)
        else Column {
            Text(line, style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = onPutBack, modifier = Modifier.offset(x = (-12).dp)) { Text("Put back now") }
        }
    }
    val others = automation.triggers.filterNot { it.canEnd }
    if (automation.putBack && others.isNotEmpty()) {
        val sentences = others.sentence().replaceFirstChar { it.lowercase() }
        SecondaryText("Runs started $sentences aren't put back.")
    }
}

/** Such as "Next run today at 9:00 PM", or null if nothing is set for a time. */
@Composable
private fun nextLine(automation: Automation): String? {
    val now = System.currentTimeMillis()
    val at = nextAlarm(automation.triggers, now) ?: return null
    val today = dayBounds(now)
    val day = when {
        at < today.last -> "today"
        at < dayBounds(today.last).last -> "tomorrow"
        // A polar day or night can put it months away, where a weekday wouldn't say which
        at - now < 6 * 86_400_000L -> "on ${weekday(at)}"
        else -> "on ${date(at)}"
    }
    // Whether the conditions will be met then isn't known yet
    val what = if (automation.conditions == NO_CONDITIONS) "Next run" else "Next check"
    return "$what $day at ${timeOfDay(at)}"
}

@Composable
private fun Problem(text: String, action: String? = null, onClick: () -> Unit = {}) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // The action goes below, so that the text has the whole width
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = if (action == null) 12.dp else 4.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            if (action != null) TextButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) { Text(action) }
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
