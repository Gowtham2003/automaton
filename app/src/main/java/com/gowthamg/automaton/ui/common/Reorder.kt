package com.gowthamg.automaton.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Lets the user drag the rows of a Column into another order. Each needs [reorderRow], and its handle [reorderHandle].
 * The rows must have the item as their `key`, and no space between them.
 */
internal class ReorderState<T : Any>(
    private val items: SnapshotStateList<T>,
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback
) {
    /** How far a row is from its place, and how tall it is. */
    private class Row(val shift: Animatable<Float, AnimationVector1D> = Animatable(0f), var height: Int = 0)

    private val rows = mutableMapOf<T, Row>()
    private var dragged by mutableStateOf<T?>(null)

    private fun rowOf(item: T) = rows.getOrPut(item) { Row() }

    fun Modifier.reorderRow(item: T): Modifier = this
        .zIndex(if (item == dragged) 1f else 0f)
        .graphicsLayer { translationY = rowOf(item).shift.value }
        .onSizeChanged { rowOf(item).height = it.height }

    fun Modifier.reorderHandle(item: T): Modifier = pointerInput(item) {
        detectVerticalDragGestures(
            onDragStart = { dragged = item },
            onDragEnd = { drop(item) },
            onDragCancel = { drop(item) }
        ) { change, amount ->
            change.consume()
            drag(item, amount)
        }
    }

    private fun drag(item: T, amount: Float) {
        var shift = rowOf(item).shift.value + amount
        val index = items.indexOf(item)
        val step = if (shift > 0) 1 else -1
        val neighbour = items.getOrNull(index + step)
        if (neighbour == null) {
            // Nothing to swap with beyond the ends
            shift = 0f
        } else {
            val passed = rowOf(neighbour).height
            if (shift * step > passed / 2f) {
                items.add(index + step, items.removeAt(index))
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                // Both stay where they are on the screen, and the neighbour then slides to its new place
                shift -= step * passed
                val height = rowOf(item).height
                val other = rowOf(neighbour).shift
                now { other.snapTo(other.value + step * height); other.animateTo(0f) }
            }
        }
        now { rowOf(item).shift.snapTo(shift) }
    }

    private fun drop(item: T) {
        now {
            rowOf(item).shift.animateTo(0f)
            if (dragged == item) dragged = null
        }
    }

    /** Without waiting for the next frame, which would show a row in the wrong place. */
    private fun now(block: suspend CoroutineScope.() -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED, block = block)
    }
}

@Composable
internal fun <T : Any> rememberReorderState(items: SnapshotStateList<T>): ReorderState<T> {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    return remember(items) { ReorderState(items, scope, haptics) }
}
