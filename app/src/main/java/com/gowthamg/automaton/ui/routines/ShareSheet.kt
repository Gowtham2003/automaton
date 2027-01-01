package com.gowthamg.automaton.ui.routines

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.missingSettings
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.trigger.TriggerTile

/** Asks which of [automations] gets the shared [text]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(
    text: String,
    automations: List<Automation>,
    onChoose: (Automation) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth()) {
            item {
                Column(
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Run with this",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text.trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (automations.isEmpty()) Text("No routine that takes shared text is turned on.")
                }
            }
            items(automations, key = { it.id }) { automation ->
                val needsSetup = automation.missingSettings().isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !needsSetup, role = Role.Button) { onChoose(automation) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TriggerTile(Trigger.Share, active = !needsSetup)
                    Column(Modifier.weight(1f)) {
                        Text(
                            automation.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (needsSetup) SecondaryText("Fill in its settings in Automaton first")
                    }
                }
            }
        }
    }
}
