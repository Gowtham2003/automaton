package com.gowthamg.automaton.ui

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.gowthamg.automaton.Automation
import com.gowthamg.automaton.NO_CONDITIONS
import com.gowthamg.automaton.RunRecord
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.nextAlarm
import com.gowthamg.automaton.ui.theme.LocalPanelColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.delay

private const val TRACE_DRAW_MS = 900

/** One spike in the trace: one run, or several too close together to tell apart. */
internal class Spike(val position: Float, val failed: Boolean)

/** Milliseconds at the start of the day containing [nowMs], and of the next day. */
internal fun dayBounds(nowMs: Long): LongRange {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val start = calendar.timeInMillis
    calendar.add(Calendar.DAY_OF_YEAR, 1)
    return start..calendar.timeInMillis
}

/** Where [ms] is in the day, from 0 to 1. Days with a clock change aren't 24 hours long. */
internal fun LongRange.positionOf(ms: Long): Float = ((ms - first).toDouble() / (last - first)).toFloat()

/** Places today's [runs] (time and success) along the day, at least [minGap] apart. A merged spike failed if any run did. */
internal fun spikes(runs: List<Pair<Long, Boolean>>, day: LongRange, minGap: Float): List<Spike> =
    runs.filter { it.first >= day.first && it.first < day.last }
        .map { (time, success) -> Spike(day.positionOf(time), !success) }
        .sortedBy { it.position }
        .fold(mutableListOf()) { merged, spike ->
            val last = merged.lastOrNull()
            if (last != null && spike.position - last.position < minGap) {
                merged[merged.lastIndex] = Spike(last.position, last.failed || spike.failed)
            } else {
                merged.add(spike)
            }
            merged
        }

/**
 * The panel at the top of the first screen: what ran today and what runs next. Without a [traceHeight]
 * there is no trace. [belowStatusBar] is for when something else is already behind the status bar.
 */
@Composable
fun TodayPanel(automations: List<Automation>, runs: List<RunRecord>, belowStatusBar: Boolean, traceHeight: Dp?, onSettings: () -> Unit) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            value = System.currentTimeMillis()
        }
    }
    // A run may be newer than the last minute tick
    val shownNow = maxOf(now, runs.firstOrNull()?.triggeredAt ?: 0)
    val day = dayBounds(shownNow)
    val today = runs.filter { it.triggeredAt >= day.first && it.triggeredAt < day.last }
    val enabled = automations.filter { it.enabled }
    // Repeats are left out: they would cover the line in rings
    val upcoming = enabled.flatMap { it.triggers }.filter { it is Trigger.DailyTime || it is Trigger.Sun }
        .mapNotNull { nextAlarm(listOf(it), shownNow) }.filter { it < day.last }
    val panel = LocalPanelColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(panel.background, RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .then(if (belowStatusBar) Modifier else Modifier.statusBarsPadding())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp)
    ) {
        Row {
            Text(
                todaySummary(today),
                style = if (traceHeight == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
                color = panel.content,
                modifier = Modifier.weight(1f)
            )
            // Moved into the margin, so that the gear lines up with what's below it
            IconButton(onClick = onSettings, modifier = Modifier.offset(x = 12.dp, y = (-4).dp)) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = panel.content)
            }
        }
        nextSummary(enabled, shownNow, day)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                color = panel.secondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (traceHeight != null) {
            DayTrace(
                runs = today.map { it.triggeredAt to it.success },
                upcoming = upcoming,
                now = shownNow,
                day = day,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .height(traceHeight)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                listOf(6, 12, 18).forEach {
                    Text(timeOfDay(it, 0), style = MaterialTheme.typography.labelMedium, color = panel.secondary)
                }
            }
        }
    }
}

private fun todaySummary(today: List<RunRecord>): String {
    val failed = today.count { !it.success }
    val count = if (today.size == 1) "1 run today" else "${today.size} runs today"
    return when {
        today.isEmpty() -> "Nothing has run today"
        failed == 0 -> count
        failed == today.size && failed == 1 -> "1 run today, and it failed"
        else -> "$count, $failed failed"
    }
}

@Composable
private fun nextSummary(enabled: List<Automation>, now: Long, day: LongRange): String? {
    val (automation, at) = enabled.mapNotNull { a -> nextAlarm(a.triggers, now)?.let { a to it } }
        // After a polar day or night it can be months away, which "tomorrow" wouldn't be true for
        .filter { it.second < day.last + (day.last - day.first) }
        .minByOrNull { it.second }
        // Nothing to wait for if the user starts them all
        ?: return if (enabled.all { a -> a.triggers.all { it is Trigger.Manual || it is Trigger.Share } }) null else "Waiting for something to happen"
    return nextRunText(automation, isToday = at < day.last, timeOfDay(at))
}

/** Like the routine's page: with conditions, whether it will run isn't known yet. */
internal fun nextRunText(automation: Automation, isToday: Boolean, time: String): String {
    val whenText = "${if (isToday) "at" else "tomorrow at"} $time"
    return if (automation.conditions == NO_CONDITIONS) "${automation.name} runs $whenText"
    else "${automation.name}: next check $whenText"
}

/**
 * The day as a line: a spike up for each run, down for each failed one, a dot for now and a ring
 * for each daily run still to come.
 */
@Composable
private fun DayTrace(
    runs: List<Pair<Long, Boolean>>,
    upcoming: List<Long>,
    now: Long,
    day: LongRange,
    modifier: Modifier
) {
    var hasPlayed by rememberSaveable { mutableStateOf(false) }
    val drawn = remember { Animatable(if (hasPlayed) 1f else 0f) }
    LaunchedEffect(Unit) {
        hasPlayed = true
        drawn.animateTo(1f, tween(TRACE_DRAW_MS))
    }

    val panel = LocalPanelColors.current
    Canvas(modifier) {
        val baseline = size.height * 0.6f
        val halfSpike = 7.dp.toPx()
        val nowX = size.width * day.positionOf(now)

        drawLine(panel.faint, Offset(nowX, baseline), Offset(size.width, baseline), 2.dp.toPx(), StrokeCap.Round)
        upcoming.forEach {
            val center = Offset(size.width * day.positionOf(it), baseline)
            drawCircle(panel.background, 6.dp.toPx(), center)
            drawCircle(panel.signal, 5.dp.toPx(), center, style = Stroke(2.dp.toPx()))
        }

        val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        clipRect(right = nowX * drawn.value, top = 0f, bottom = size.height) {
            var x = 0f
            spikes(runs, day, minGap = 2 * halfSpike / size.width).forEach { spike ->
                // Kept inside the canvas, and never past now
                val center = (size.width * spike.position).coerceIn(halfSpike, maxOf(halfSpike, nowX - halfSpike))
                val direction = if (spike.failed) -1 else 1
                if (center - halfSpike > x) {
                    drawLine(panel.secondary, Offset(x, baseline), Offset(center - halfSpike, baseline), stroke.width)
                }
                val path = Path().apply {
                    moveTo(center - halfSpike, baseline)
                    lineTo(center - halfSpike * 0.3f, baseline - direction * size.height * if (spike.failed) 0.36f else 0.55f)
                    lineTo(center + halfSpike * 0.4f, baseline + direction * size.height * 0.14f)
                    lineTo(center + halfSpike, baseline)
                }
                drawPath(path, if (spike.failed) panel.failure else panel.content, style = stroke)
                x = center + halfSpike
            }
            if (nowX > x) drawLine(panel.secondary, Offset(x, baseline), Offset(nowX, baseline), stroke.width)
        }
        drawCircle(panel.signal, 5.dp.toPx(), Offset(nowX * drawn.value, baseline))
    }
}

/** An automation's last runs, oldest first: a tall bar for each, or a short one below the line if it failed. */
@Composable
internal fun RunStrip(runs: List<RunRecord>, modifier: Modifier = Modifier) {
    val ok: Color = MaterialTheme.colorScheme.primary
    val failed = MaterialTheme.colorScheme.error
    val line = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().height(40.dp)) {
        val baseline = size.height * 0.65f
        val step = 10.dp.toPx()
        val fits = (size.width / step).toInt()
        drawLine(line, Offset(0f, baseline), Offset(size.width, baseline), 1.dp.toPx())
        // Newest at the right edge
        runs.take(fits).forEachIndexed { i, run ->
            val x = size.width - step * (i + 0.5f)
            val end = if (run.success) 2.dp.toPx() else size.height - 2.dp.toPx()
            drawLine(if (run.success) ok else failed, Offset(x, baseline), Offset(x, end), 4.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** "Today", "Yesterday" or a date. */
@Composable
internal fun dayName(epochMs: Long): String {
    val today = dayBounds(System.currentTimeMillis())
    return when {
        epochMs >= today.first -> "Today"
        epochMs >= dayBounds(today.first - 1).first -> "Yesterday"
        else -> SimpleDateFormat("EEEE d MMMM", LocalConfiguration.current.locales[0]).format(Date(epochMs))
    }
}

/** White status bar icons while a dark panel is behind them. */
@Composable
internal fun LightStatusBarIcons() {
    val view = LocalView.current
    val isDark = isSystemInDarkTheme()
    DisposableEffect(isDark) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = !isDark }
    }
}
