package com.gowthamg.automaton.ui.common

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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val STEP_TILE_SIZE = 36.dp
private val STEP_PADDING = 8.dp

/** A trigger, condition or action in words. [tile] must be [STEP_TILE_SIZE] wide. */
internal class Step(val text: String, val tile: @Composable () -> Unit)

/** The line that joins the tiles at the start of each row, which cover it. [center] is the middle of a tile. */
@Composable
internal fun Modifier.stepLine(isFirst: Boolean, isLast: Boolean, center: Dp): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val inset = STEP_TILE_SIZE.toPx() / 2
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - inset else inset
        val top = if (isFirst) center.toPx() else 0f
        val bottom = if (isLast) center.toPx() else size.height
        drawLine(color, Offset(x, top), Offset(x, bottom), 2.dp.toPx())
    }
}

/** What happens, from top to bottom, with a line that joins the tiles. */
@Composable
internal fun Steps(steps: List<Step>) {
    Column {
        steps.forEachIndexed { index, step ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .stepLine(index == 0, index == steps.lastIndex, STEP_PADDING + STEP_TILE_SIZE / 2)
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
