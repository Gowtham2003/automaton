package com.gowthamg.automaton.ui.condition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.BatteryCondition
import com.gowthamg.automaton.model.Condition
import com.gowthamg.automaton.model.ConditionJson
import com.gowthamg.automaton.model.MAX_GROUP_DEPTH
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.ui.action.NeutralTile
import com.gowthamg.automaton.ui.common.AddStepButton
import com.gowthamg.automaton.ui.common.MenuItem
import com.gowthamg.automaton.ui.common.STEP_TILE_SIZE
import com.gowthamg.automaton.ui.common.ScriptSheet
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.Step
import com.gowthamg.automaton.ui.common.StepCard
import com.gowthamg.automaton.ui.common.TypeRow
import com.gowthamg.automaton.ui.trigger.BatteryLevelFields
import com.gowthamg.automaton.ui.trigger.CalendarPicker
import com.gowthamg.automaton.ui.trigger.ConnectedChips
import com.gowthamg.automaton.ui.trigger.TimeButton
import com.gowthamg.automaton.ui.trigger.TriggerTile
import com.gowthamg.automaton.ui.trigger.WifiFields
import com.gowthamg.automaton.ui.trigger.timeOfDay
import org.json.JSONObject
import java.text.DateFormatSymbols
import java.util.Calendar

private class ConditionType(val name: String, val description: String, val condition: Condition)

/** One of each kind that can be added, as the user sees them. */
private val CONDITION_TYPES = listOf(
    ConditionType("Time of day", "Between two times", Condition.TimeRange(9 * 60, 18 * 60)),
    ConditionType("Days of the week", "Such as weekdays only", Condition.Days((Calendar.MONDAY..Calendar.FRIDAY).toSet())),
    ConditionType("Charger", "Connected or not", Condition.Charger(connected = true)),
    ConditionType("Screen", "On or off", Condition.Screen(on = true)),
    ConditionType("Battery level", "Below or above a percentage", Condition.Battery(20, BatteryCondition.ABOVE)),
    ConditionType("Internet", "Connected or not", Condition.Internet(connected = true)),
    ConditionType("Wi-Fi network", "Connected or not, any network or one", Condition.Wifi("", connected = true)),
    ConditionType("Calendar event", "During an event or not", Condition.CalendarEvent()),
    // Mostly wanted for "or" inside "and"
    ConditionType("Group", "Several conditions where any or all have to be met", Condition.Group(any = true))
)

internal val ConditionsSaver = Saver<Condition.Group, String>(
    save = { ConditionJson.encode(it).toString() },
    restore = { ConditionJson.decode(JSONObject(it)) }
)

/** The trigger that looks at the same thing, for its icon and colour. */
private fun Condition.lookalike(): Trigger = when (this) {
    is Condition.TimeRange, is Condition.Days, is Condition.Group -> Trigger.DailyTime(0, 0)
    is Condition.Charger -> Trigger.Charger(connected)
    is Condition.Screen -> Trigger.Screen(if (on) ScreenState.ON else ScreenState.OFF)
    is Condition.Battery -> Trigger.BatteryLevel(threshold, condition)
    is Condition.Wifi -> Trigger.Wifi(ssid, connected)
    is Condition.Internet -> Trigger.NetworkChange
    is Condition.CalendarEvent -> Trigger.CalendarEvent()
}

/** Monday to Sunday, or as the phone's language orders them. */
private fun orderedDays(): List<Int> {
    val first = Calendar.getInstance().firstDayOfWeek
    return List(7) { (first - Calendar.SUNDAY + it) % 7 + Calendar.SUNDAY }
}

@Composable
private fun dayName(day: Int): String =
    DateFormatSymbols.getInstance(LocalConfiguration.current.locales[0]).shortWeekdays[day]

/** For example "it is between 9:00 and 18:00". Follows "only if". */
@Composable
internal fun Condition.sentence(): String = when (this) {
    is Condition.TimeRange ->
        if (from == to) "it is any time of day"
        else "it is between ${timeOfDay(from / 60, from % 60)} and ${timeOfDay(to / 60, to % 60)}"
    is Condition.Days -> "it is ${joinedWithOr(orderedDays().filter { it in days }.map { dayName(it) })}"
    is Condition.Screen -> if (on) "the screen is on" else "the screen is off"
    is Condition.Charger -> if (connected) "the charger is connected" else "the charger is disconnected"
    is Condition.Battery -> "the battery is ${condition.label} $threshold%"
    is Condition.Internet -> if (connected) "the phone is online" else "the phone is offline"
    is Condition.Wifi -> when {
        connected -> "connected to ${ssid.ifEmpty { "Wi-Fi" }}"
        else -> "not connected to ${ssid.ifEmpty { "Wi-Fi" }}"
    }
    is Condition.CalendarEvent -> buildString {
        append(if (during) "an event" else "no event")
        if (words.isNotEmpty()) append(" with “$words” in its title")
        append(" is happening")
        if (calendar.isNotEmpty()) append(" in the $calendar calendar")
        if (allDay) append(", including all-day events")
    }
    is Condition.Group -> conditions.map { if (it is Condition.Group) "(${it.sentence()})" else it.sentence() }
        .joinToString(if (any) " or " else " and ")
}

private fun joinedWithOr(names: List<String>) =
    if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString() + " or " + names.last()

/** Read as one sentence: "Only if ...", then "And ..." or "Or ...". */
@Composable
internal fun Condition.Group.steps(): List<Step> = conditions.mapIndexed { i, condition ->
    // For a group, whatever comes first in it
    val shown = generateSequence(condition) { (it as? Condition.Group)?.conditions?.firstOrNull() }.last()
    val start = if (i == 0) "Only if" else if (any) "Or" else "And"
    Step("$start ${condition.sentence()}") { TriggerTile(shown.lookalike(), size = STEP_TILE_SIZE) }
}

@Composable
private fun ConditionTile(condition: Condition, size: Dp = STEP_TILE_SIZE) {
    if (condition is Condition.Group) NeutralTile(Icons.AutoMirrored.Filled.List, size)
    else TriggerTile(condition.lookalike(), size = size)
}

/** Edits [group]; [depth] is how many groups it is inside of, counting itself. */
@Composable
internal fun ConditionsEditor(
    group: Condition.Group,
    onChange: (Condition.Group) -> Unit,
    isCalendarAllowed: Boolean,
    onAllowCalendar: () -> Unit,
    depth: Int = 1
) {
    // The positions of the open ones
    var open by rememberSaveable { mutableStateOf(emptySet<Int>()) }
    var isAdding by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<Int?>(null) }

    if (group.conditions.size > 1 || depth > 1) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!group.any, onClick = { onChange(group.copy(any = false)) }, label = { Text("All of these") })
            FilterChip(group.any, onClick = { onChange(group.copy(any = true)) }, label = { Text("Any of these") })
        }
    }
    group.conditions.forEachIndexed { index, condition ->
        ConditionCard(
            condition = condition,
            depth = depth,
            isOpen = index in open,
            isNew = index == added,
            isCalendarAllowed = isCalendarAllowed,
            onAllowCalendar = onAllowCalendar,
            onOpenChange = { open = if (it) open + index else open - index },
            onChange = { changed ->
                onChange(group.copy(conditions = group.conditions.toMutableList().apply { set(index, changed) }))
            },
            onRemove = {
                added = null
                open = open.filter { it != index }.map { if (it > index) it - 1 else it }.toSet()
                onChange(group.copy(conditions = group.conditions.filterIndexed { i, _ -> i != index }))
            }
        )
    }
    AddStepButton("Add condition", isEmpty = group.conditions.isEmpty()) { isAdding = true }

    if (isAdding) {
        ScriptSheet("Add condition", onDismiss = { isAdding = false }) {
            Column {
                CONDITION_TYPES.filter { it.condition !is Condition.Group || depth < MAX_GROUP_DEPTH }.forEach { type ->
                    TypeRow(
                        type.name, type.description,
                        onClick = {
                            isAdding = false
                            added = group.conditions.size
                            open = open + group.conditions.size
                            onChange(group.copy(conditions = group.conditions + type.condition))
                        }
                    ) { ConditionTile(type.condition, size = 40.dp) }
                }
            }
        }
    }
}

@Composable
private fun ConditionCard(
    condition: Condition,
    depth: Int,
    isOpen: Boolean,
    isNew: Boolean,
    isCalendarAllowed: Boolean,
    onAllowCalendar: () -> Unit,
    onOpenChange: (Boolean) -> Unit,
    onChange: (Condition) -> Unit,
    onRemove: () -> Unit
) {
    StepCard(
        title = CONDITION_TYPES.first { it.condition::class == condition::class }.name,
        sentence = condition.sentence().replaceFirstChar { it.uppercase() }.ifEmpty { "An empty group" },
        isOpen = isOpen,
        onOpenChange = onOpenChange,
        menu = listOf(MenuItem("Remove", onRemove)),
        isNew = isNew,
        // Alternating, so that a group inside a group stands out
        color = MaterialTheme.colorScheme.run { if (depth % 2 == 1) surfaceContainerLowest else surfaceContainerHigh },
        tile = { ConditionTile(condition) }
    ) {
        when (condition) {
            is Condition.TimeRange -> TimeRangeFields(condition, onChange)
            is Condition.Days -> DaysField(condition, onChange)
            is Condition.Charger -> ConnectedChips(condition.connected) { onChange(Condition.Charger(it)) }
            is Condition.Screen -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(condition.on, onClick = { onChange(Condition.Screen(true)) }, label = { Text("On") })
                FilterChip(!condition.on, onClick = { onChange(Condition.Screen(false)) }, label = { Text("Off") })
            }
            is Condition.Battery ->
                BatteryLevelFields(Trigger.BatteryLevel(condition.threshold, condition.condition)) {
                    onChange(Condition.Battery(it.threshold, it.condition))
                }
            is Condition.Internet -> ConnectedChips(condition.connected) { onChange(Condition.Internet(it)) }
            is Condition.Wifi -> WifiFields(Trigger.Wifi(condition.ssid, condition.connected)) {
                onChange(Condition.Wifi(it.ssid, it.connected))
            }
            is Condition.CalendarEvent ->
                CalendarConditionFields(condition, isCalendarAllowed, onAllowCalendar, onChange)
            is Condition.Group ->
                ConditionsEditor(condition, onChange, isCalendarAllowed, onAllowCalendar, depth + 1)
        }
    }
}

@Composable
private fun CalendarConditionFields(
    condition: Condition.CalendarEvent,
    isAllowed: Boolean,
    onAllow: () -> Unit,
    onChange: (Condition) -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(condition.during, onClick = { onChange(condition.copy(during = true)) }, label = { Text("During an event") })
        FilterChip(!condition.during, onClick = { onChange(condition.copy(during = false)) }, label = { Text("Not during an event") })
    }
    if (isAllowed) CalendarPicker(condition.calendar, condition.account) { calendar, account ->
        onChange(condition.copy(calendar = calendar, account = account))
    }
    else {
        SecondaryText("To check this and let you choose a calendar, Automaton needs to read your calendar.")
        TextButton(onClick = onAllow) { Text("Allow") }
    }
    OutlinedTextField(
        value = condition.words,
        onValueChange = { onChange(condition.copy(words = it)) },
        label = { Text("Title contains") },
        placeholder = { Text("Any event") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(condition.allDay, role = Role.Switch) { onChange(condition.copy(allDay = it)) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Include all-day events", Modifier.weight(1f))
        Switch(condition.allDay, onCheckedChange = null)
    }
    SecondaryText(
        "Declined, cancelled and free events are ignored." +
            if (condition.allDay) " All-day events count even if marked free." else ""
    )
}

@Composable
private fun TimeRangeFields(range: Condition.TimeRange, onChange: (Condition) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TimeButton(range.from / 60, range.from % 60) { hour, minute -> onChange(range.copy(from = hour * 60 + minute)) }
        Text("to")
        TimeButton(range.to / 60, range.to % 60) { hour, minute -> onChange(range.copy(to = hour * 60 + minute)) }
    }
    if (range.from > range.to) SecondaryText("Until the next day")
    if (range.from == range.to) SecondaryText("All day")
}

@Composable
private fun DaysField(condition: Condition.Days, onChange: (Condition) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        orderedDays().forEach { day ->
            val selected = day in condition.days
            FilterChip(
                selected = selected,
                onClick = {
                    val days = if (selected) condition.days - day else condition.days + day
                    // Without any day it could never run
                    if (days.isNotEmpty()) onChange(Condition.Days(days))
                },
                label = { Text(dayName(day)) }
            )
        }
    }
}
