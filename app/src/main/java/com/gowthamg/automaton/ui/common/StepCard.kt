package com.gowthamg.automaton.ui.common

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** A trigger or an action being edited. Only an open one shows its fields. [isNew] if the user just added it. */
internal class Draft<T>(initial: T, isOpen: Boolean, val isNew: Boolean = false) {
    var value by mutableStateOf(initial)
    var isOpen by mutableStateOf(isOpen)
}

internal fun <T> draftsSaver(encode: (List<T>) -> String, decode: (String) -> List<T>) =
    Saver<SnapshotStateList<Draft<T>>, Pair<String, BooleanArray>>(
        save = { drafts -> encode(drafts.map { it.value }) to drafts.map { it.isOpen }.toBooleanArray() },
        restore = { (json, open) ->
            decode(json).mapIndexed { i, value -> Draft(value, open.getOrElse(i) { false }) }.toMutableStateList()
        }
    )

internal class MenuItem(val label: String, val onClick: () -> Unit)

internal val STEP_HEADER_HEIGHT = 56.dp
private val STEP_SHAPE = RoundedCornerShape(20.dp)

/**
 * A trigger, condition or action in the editor. Closed, it only says what it does in a [sentence]; open, it
 * shows its [fields]. The [notice] below them is always shown. [openActions] are buttons next to Done. If it
 * [isNew], the form scrolls to it. With a [handle], it can be dragged; the [menu] must offer the same.
 */
@Composable
internal fun StepCard(
    title: String,
    sentence: String,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    menu: List<MenuItem>,
    modifier: Modifier = Modifier,
    isNew: Boolean = false,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    headerColor: Color = color,
    headerContentColor: Color = MaterialTheme.colorScheme.onSurface,
    tile: (@Composable () -> Unit)? = null,
    handle: Modifier? = null,
    notice: (@Composable ColumnScope.() -> Unit)? = null,
    openActions: @Composable RowScope.() -> Unit = {},
    fields: @Composable ColumnScope.() -> Unit
) {
    val intoView = remember { BringIntoViewRequester() }
    if (isNew) LaunchedEffect(Unit) { intoView.bringIntoView() }
    Card(
        shape = STEP_SHAPE,
        colors = CardDefaults.cardColors(containerColor = color, contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(intoView)
    ) {
        Column(Modifier.animateContentSize()) {
            CompositionLocalProvider(LocalContentColor provides headerContentColor) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerColor)
                        .clickable(
                            onClickLabel = if (isOpen) "Close" else "Edit",
                            role = Role.Button,
                            onClick = { onOpenChange(!isOpen) }
                        )
                        .heightIn(min = STEP_HEADER_HEIGHT)
                        .padding(start = 12.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tile?.invoke()
                    Text(
                        if (isOpen) title else sentence,
                        style = MaterialTheme.typography.run { if (isOpen) titleSmall else bodyLarge },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (handle != null) {
                            Icon(
                                AutomatonIcons.DragHandle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = handle.padding(horizontal = 8.dp, vertical = 12.dp)
                            )
                        }
                        StepMenu(title, menu)
                    }
                }
            }
            if (isOpen || notice != null) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = if (isOpen) 12.dp else 0.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isOpen) fields()
                    notice?.invoke(this)
                    if (isOpen) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            openActions()
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { onOpenChange(false) }) { Text("Done") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepMenu(title: String, items: List<MenuItem>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Options for $title")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(text = { Text(item.label) }, onClick = { expanded = false; item.onClick() })
            }
        }
    }
}

/** Adds a step: a slot to fill while there is none ([isEmpty]), and a quiet button after that. */
@Composable
internal fun AddStepButton(label: String, isEmpty: Boolean, onClick: () -> Unit) {
    if (!isEmpty) {
        // Its icon starts at the margin
        TextButton(onClick = onClick, modifier = Modifier.offset(x = (-16).dp)) { AddLabel(label) }
        return
    }
    val color = MaterialTheme.colorScheme.outline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(STEP_SHAPE)
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                val dash = 6.dp.toPx()
                drawRoundRect(
                    color,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(20.dp.toPx() - stroke / 2),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = STEP_HEADER_HEIGHT)
            .padding(12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { AddLabel(label) }
    }
}

@Composable
private fun AddLabel(label: String) {
    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
}

/** A kind of trigger, condition or action to choose in a sheet. */
@Composable
internal fun TypeRow(name: String, description: String, onClick: () -> Unit, tile: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tile()
        Column {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            SecondaryText(description)
        }
    }
}

/** Scrolls the form to the first thing that keeps it from being saved. */
internal class ProblemFinder {
    private val intoView = BringIntoViewRequester()
    private var shown by mutableStateOf<Any?>(null)
    private var timesShown by mutableIntStateOf(0)

    /** [problem] is the key that its part of the form gave to [problemAnchor]. */
    fun show(problem: Any?) {
        shown = problem
        timesShown++
    }

    fun Modifier.problemAnchor(problem: Any): Modifier =
        if (problem == shown) bringIntoViewRequester(intoView) else this

    @Composable
    fun ScrollEffect() {
        // Counted, so that saving again scrolls back to the same problem
        LaunchedEffect(timesShown) {
            if (timesShown == 0) return@LaunchedEffect
            intoView.bringIntoView()
            // A step that has to open first only then has its full height
            delay(STEP_OPENING_MS)
            intoView.bringIntoView()
        }
    }
}

private const val STEP_OPENING_MS = 400L

@Composable
internal fun ProblemText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}
