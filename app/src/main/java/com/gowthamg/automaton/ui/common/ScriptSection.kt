package com.gowthamg.automaton.ui.common

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.ui.code.highlighted

@Composable
internal fun ScriptSection(script: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Its text lines up with the other sections, without the button's own padding
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.offset(x = (-12).dp)) {
        Text(if (expanded) "Hide script" else "Show script")
    }
    if (expanded) {
        SelectionContainer {
            Text(highlighted(script), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
        }
    }
}
