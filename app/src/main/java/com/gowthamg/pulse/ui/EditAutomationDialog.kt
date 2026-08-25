package com.gowthamg.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gowthamg.pulse.Automation
import com.gowthamg.pulse.BatteryCondition
import com.gowthamg.pulse.TRIGGER_TYPES
import com.gowthamg.pulse.Trigger
import kotlin.math.roundToInt

private const val DEFAULT_AUTOMATION_SCRIPT =
    "// context.event  — trigger name\n// context.data   — trigger payload\ntoast('Network: ' + context.data.type);"

@Composable
fun EditAutomationDialog(
    automation: Automation?,
    onSave: (Automation) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(automation?.name ?: "") }
    var script by rememberSaveable { mutableStateOf(automation?.script ?: DEFAULT_AUTOMATION_SCRIPT) }
    val triggers = remember {
        (automation?.triggers ?: listOf(Trigger.NetworkChange)).map { TriggerDraft(it) }.toMutableStateList()
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete automation?") },
            text = { Text("\"${automation?.name}\" will be permanently removed.") },
            confirmButton = {
                TextButton(onClick = { onDelete?.invoke() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (automation == null) "New Automation" else "Edit Automation") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                triggers.forEach { draft ->
                    key(draft) {
                        TriggerEditor(
                            draft = draft,
                            onRemove = if (triggers.size > 1) ({ triggers.remove(draft) }) else null
                        )
                    }
                }
                TextButton(onClick = { triggers.add(TriggerDraft(Trigger.DailyTime(8, 0))) }) {
                    Text("Add trigger")
                }

                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it },
                    label = { Text("Script") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    minLines = 5
                )

                if (onDelete != null) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) return@Button
                    val chosen = triggers.map { it.trigger }.distinct()
                    onSave(
                        (automation ?: Automation(name = name, triggers = chosen, script = script))
                            .copy(name = name.trim(), triggers = chosen, script = script)
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** A trigger being edited. */
private class TriggerDraft(initial: Trigger) {
    var trigger by mutableStateOf(initial)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TriggerEditor(draft: TriggerDraft, onRemove: (() -> Unit)?) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedDropdownMenuBox(expanded = menuExpanded, onExpandedChange = { menuExpanded = it }) {
            OutlinedTextField(
                value = draft.trigger.typeName,
                onValueChange = {},
                readOnly = true,
                label = { Text("Trigger") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuExpanded) },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                TRIGGER_TYPES.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type.typeName) },
                        onClick = {
                            if (type.typeName != draft.trigger.typeName) draft.trigger = type
                            menuExpanded = false
                        }
                    )
                }
            }
        }

        when (val trigger = draft.trigger) {
            is Trigger.NetworkChange -> {}
            is Trigger.DailyTime -> DailyTimeFields(trigger) { draft.trigger = it }
            is Trigger.BatteryLevel -> BatteryLevelFields(trigger) { draft.trigger = it }
        }

        if (onRemove != null) {
            TextButton(onClick = onRemove) { Text("Remove trigger") }
        }
    }
}

@Composable
private fun DailyTimeFields(trigger: Trigger.DailyTime, onChange: (Trigger.DailyTime) -> Unit) {
    // Kept as text so a field can be empty while typing
    var hour by remember { mutableStateOf(trigger.hour.toString()) }
    var minute by remember { mutableStateOf(trigger.minute.toString()) }

    fun update() = onChange(
        Trigger.DailyTime(
            hour   = hour.toIntOrNull()?.coerceIn(0, 23) ?: 8,
            minute = minute.toIntOrNull()?.coerceIn(0, 59) ?: 0
        )
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = hour,
            onValueChange = { if (it.length <= 2) { hour = it; update() } },
            label = { Text("Hour (0–23)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = minute,
            onValueChange = { if (it.length <= 2) { minute = it; update() } },
            label = { Text("Minute (0–59)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun BatteryLevelFields(trigger: Trigger.BatteryLevel, onChange: (Trigger.BatteryLevel) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Threshold: ${trigger.threshold}%", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = trigger.threshold.toFloat(),
            onValueChange = { onChange(trigger.copy(threshold = it.roundToInt())) },
            valueRange = 1f..99f,
            steps = 97,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = trigger.condition == BatteryCondition.BELOW,
                onClick  = { onChange(trigger.copy(condition = BatteryCondition.BELOW)) },
                label    = { Text("Below") }
            )
            FilterChip(
                selected = trigger.condition == BatteryCondition.ABOVE,
                onClick  = { onChange(trigger.copy(condition = BatteryCondition.ABOVE)) },
                label    = { Text("Above") }
            )
        }
    }
}
