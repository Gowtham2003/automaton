package com.gowthamg.automaton.ui.trigger

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.SwitchRow

/** [showProblem] once the user tried to save without choosing anything. */
@Composable
internal fun SmsFields(trigger: Trigger.TextMessage, showProblem: Boolean, onChange: (Trigger.TextMessage) -> Unit) {
    // Turned either way, it starts from empty filters
    SwitchRow("Any message", trigger.any) { onChange(Trigger.TextMessage(any = it)) }
    if (!trigger.any) {
        OutlinedTextField(
            value = trigger.from,
            onValueChange = { onChange(trigger.copy(from = it)) },
            label = { Text("From") },
            placeholder = { Text("Anyone") },
            supportingText = { Text("A number or a sender's name.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = trigger.words,
            onValueChange = { onChange(trigger.copy(words = it)) },
            label = { Text("Contains") },
            placeholder = { Text("Any text") },
            supportingText = { Text("Words in the message. Capitals don't matter.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (showProblem && !trigger.isChosen) {
        Text(
            "Enter a sender or some words, or turn on Any message",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
    SecondaryText(
        "Android needs SMS access for this, which you can allow after saving. Some one-time codes arrive hours late. " +
            "A sender's name or number can be faked."
    )
}
