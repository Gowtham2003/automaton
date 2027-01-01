package com.gowthamg.automaton.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

@Composable
internal fun ConnectedChips(connected: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = connected, onClick = { onChange(true) }, label = { Text("Connected") })
        FilterChip(selected = !connected, onClick = { onChange(false) }, label = { Text("Disconnected") })
    }
}
