package com.gowthamg.automaton.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.BatteryCondition
import com.gowthamg.automaton.Condition
import com.gowthamg.automaton.ConditionJson
import com.gowthamg.automaton.MAX_GROUP_DEPTH
import com.gowthamg.automaton.Trigger
import org.json.JSONObject
import java.text.DateFormatSymbols
import java.util.Calendar

/** One of each kind that can be added, with its name in the menu. */
private val CONDITION_TYPES = listOf(
    "Time of day" to Condition.TimeRange(9 * 60, 18 * 60),
    "Days of the week" to Condition.Days((Calendar.MONDAY..Calendar.FRIDAY).toSet()),
    "Charger" to Condition.Charger(connected = true),
    "Battery level" to Condition.Battery(20, BatteryCondition.ABOVE),
    "Wi-Fi network" to Condition.Wifi("", connected = true)
)

internal val ConditionsSaver = Saver<Condition.Group, String>(
    save = { ConditionJson.encode(it).toString() },
    restore = { ConditionJson.decode(JSONObject(it)) }
)

/** The trigger that looks at the same thing, for its icon and colour. */
private fun Condition.lookalike(): Trigger = when (this) {
    is Condition.TimeRange, is Condition.Days, is Condition.Group -> Trigger.DailyTime(0, 0)
    is Condition.Charger -> Trigger.Charger(connected)
    is Condition.Battery -> Trigger.BatteryLevel(threshold, condition)
    is Condition.Wifi -> Trigger.Wifi(ssid, connected)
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
    is Condition.Charger -> if (connected) "the charger is connected" else "the charger is disconnected"
    is Condition.Battery -> "the battery is ${condition.label} $threshold%"
    is Condition.Wifi -> when {
        connected -> "connected to ${ssid.ifEmpty { "Wi-Fi" }}"
        else -> "not connected to ${ssid.ifEmpty { "Wi-Fi" }}"
    }
    is Condition.Group -> conditions.map { if (it is Condition.Group) "(${it.sentence()})" else it.sentence() }
        .joinToString(if (any) " or " else " and ")
}

private fun joinedWithOr(names: List<String>) =
    if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString() + " or " + names.last()

/** The conditions on an automation's or plugin's page. Shows nothing if there are none. */
@Composable
internal fun ConditionSection(group: Condition.Group) {
    if (group.conditions.isEmpty()) return
    SectionTitle("Only if")
    if (group.conditions.size > 1) SecondaryText(if (group.any) "Any of these:" else "All of these:")
    group.conditions.forEach { condition ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            // For a group, whatever comes first in it
            val shown = generateSequence(condition) { (it as? Condition.Group)?.conditions?.firstOrNull() }.last()
            TriggerTile(shown.lookalike(), size = 36.dp)
            Text(condition.sentence().replaceFirstChar { it.uppercase() })
        }
    }
}

/** Edits [group]; [depth] is how many groups it is inside of, counting itself. */
@Composable
internal fun ConditionsEditor(group: Condition.Group, onChange: (Condition.Group) -> Unit, depth: Int = 1) {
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
            onChange = { changed ->
                onChange(group.copy(conditions = group.conditions.toMutableList().apply { set(index, changed) }))
            },
            onRemove = {
                onChange(group.copy(conditions = group.conditions.filterIndexed { i, _ -> i != index }))
            }
        )
    }
    AddCondition(canAddGroup = depth < MAX_GROUP_DEPTH) { onChange(group.copy(conditions = group.conditions + it)) }
}

@Composable
private fun AddCondition(canAddGroup: Boolean, onAdd: (Condition) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text("Add condition") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CONDITION_TYPES.forEach { (name, condition) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; onAdd(condition) })
            }
            if (canAddGroup) {
                DropdownMenuItem(
                    text = { Text("Group") },
                    // Mostly wanted for "or" inside "and"
                    onClick = { expanded = false; onAdd(Condition.Group(any = true)) }
                )
            }
        }
    }
}

@Composable
private fun ConditionCard(condition: Condition, depth: Int, onChange: (Condition) -> Unit, onRemove: () -> Unit) {
    // Alternating, so that a group inside a group stands out
    val color = MaterialTheme.colorScheme.run { if (depth % 2 == 1) surfaceContainerLowest else surfaceContainerHigh }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = color),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (condition !is Condition.Group) TriggerTile(condition.lookalike(), size = 36.dp)
                Text(
                    CONDITION_TYPES.firstOrNull { it.second::class == condition::class }?.first ?: "Group",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Remove condition") }
            }
            when (condition) {
                is Condition.TimeRange -> TimeRangeFields(condition, onChange)
                is Condition.Days -> DaysField(condition, onChange)
                is Condition.Charger -> ConnectedChips(condition.connected) { onChange(Condition.Charger(it)) }
                is Condition.Battery ->
                    BatteryLevelFields(Trigger.BatteryLevel(condition.threshold, condition.condition)) {
                        onChange(Condition.Battery(it.threshold, it.condition))
                    }
                is Condition.Wifi -> WifiFields(Trigger.Wifi(condition.ssid, condition.connected)) {
                    onChange(Condition.Wifi(it.ssid, it.connected))
                }
                is Condition.Group -> ConditionsEditor(condition, onChange, depth + 1)
            }
        }
    }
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
