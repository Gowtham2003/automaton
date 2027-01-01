package com.gowthamg.automaton.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.ui.trigger.TriggerTile

/** The name and what kind of trigger starts it, at the top of an automation's or plugin's page. */
@Composable
internal fun AutomationHeader(name: String, trigger: Trigger, active: Boolean = true, trailing: @Composable () -> Unit = {}) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        TriggerTile(trigger, size = 64.dp, active = active)
        Text(
            name,
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
        trailing()
    }
}
