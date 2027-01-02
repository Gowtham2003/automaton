package com.gowthamg.automaton.ui.common

import android.text.format.DateFormat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Calendar

/** Follows the phone's 12 or 24 hour setting, like the time picker. */
@Composable
internal fun timeOfDay(hour: Int, minute: Int): String = timeOfDay(
    Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }.timeInMillis
)

@Composable
internal fun timeOfDay(epochMs: Long): String =
    DateFormat.getTimeFormat(LocalContext.current).format(epochMs)

/** Shows a time, or [unset] instead of it, and lets the user pick another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeButton(hour: Int, minute: Int, unset: String? = null, onChange: (hour: Int, minute: Int) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showPicker = true }) {
        Text(unset ?: timeOfDay(hour, minute), style = MaterialTheme.typography.titleMedium)
    }
    if (showPicker) {
        val state = rememberTimePickerState(hour, minute)
        AlertDialog(
            onDismissRequest = { showPicker = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = { onChange(state.hour, state.minute); showPicker = false }) {
                    Text("OK")
                }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        )
    }
}
