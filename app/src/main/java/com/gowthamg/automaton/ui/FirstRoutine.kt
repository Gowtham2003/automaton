package com.gowthamg.automaton.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.Idea
import com.gowthamg.automaton.NO_CONDITIONS
import com.gowthamg.automaton.STARTER_IDEAS

/** The home screen while there are no routines: a few to start from, each drawn like the row it becomes. */
@Composable
internal fun FirstRoutine(
    onIdea: (Idea) -> Unit,
    onBrowsePlugins: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().padding(top = 24.dp)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp)) {
            Text(
                "Pick a first routine",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
            SecondaryText("You can change anything before saving.")
        }
        STARTER_IDEAS.forEach { IdeaRow(it, onClick = { onIdea(it) }) }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            TextButton(onClick = onBrowsePlugins) { Text("Browse plugins") }
            TextButton(onClick = onRestore) { Text("Restore a backup") }
        }
    }
}

@Composable
private fun IdeaRow(idea: Idea, onClick: () -> Unit) {
    // Without triggers, this is only what it does, and never the text the user would write themselves
    val what = suggestedName(emptyList(), idea.actions).orEmpty().replaceFirstChar { it.lowercase() }
    val conditions = if (idea.conditions == NO_CONDITIONS) "" else ", with conditions"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TriggerTile(idea.trigger)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(idea.name, style = MaterialTheme.typography.titleMedium)
            SecondaryText("${idea.trigger.sentence()}, $what$conditions")
        }
    }
}
