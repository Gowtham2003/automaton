package com.gowthamg.automaton.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.script.JsBridge
import com.gowthamg.automaton.ui.theme.LocalPanelColors

/** What a script printed, with its errors in another colour. */
@Composable
internal fun OutputPanel(output: List<JsBridge.OutputLine>) {
    val panel = LocalPanelColors.current
    SelectionContainer(
        Modifier
            .fillMaxWidth()
            .background(panel.background, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                output.forEachIndexed { i, line ->
                    if (i > 0) append('\n')
                    if (line.isError) withStyle(SpanStyle(color = panel.failure)) { append(line.text) }
                    else append(line.text)
                }
            },
            color = panel.content,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
        )
    }
}
