package com.gowthamg.automaton.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val STEP_TILE_SIZE = 36.dp
private val STEP_PADDING = 8.dp

/** A trigger, condition or action in words. [tile] must be [STEP_TILE_SIZE] wide. */
internal class Step(val text: String, val tile: @Composable () -> Unit)

/** What happens, from top to bottom, with a line that joins the tiles. */
@Composable
internal fun Steps(steps: List<Step>) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Column {
        steps.forEachIndexed { index, step ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // The tiles cover the parts of the line behind them
                    .drawBehind {
                        val inset = STEP_TILE_SIZE.toPx() / 2
                        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - inset else inset
                        val center = STEP_PADDING.toPx() + inset
                        val top = if (index == 0) center else 0f
                        val bottom = if (index == steps.lastIndex) center else size.height
                        drawLine(color, Offset(x, top), Offset(x, bottom), 2.dp.toPx())
                    }
                    .padding(vertical = STEP_PADDING),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                step.tile()
                // One line is centred on the tile; a long text starts next to it
                Text(
                    step.text,
                    Modifier
                        .weight(1f)
                        .heightIn(min = STEP_TILE_SIZE)
                        .wrapContentHeight()
                )
            }
        }
    }
}
