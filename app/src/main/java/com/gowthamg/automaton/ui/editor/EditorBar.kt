package com.gowthamg.automaton.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.NO_OUTPUT
import com.gowthamg.automaton.script.JsBridge

/** What the button that tries [actions] says, or null if there is nothing it could show. */
internal fun tryLabel(actions: List<Action>, isTrying: Boolean, isDone: Boolean): String? = when {
    // Their cards have no Try either
    actions.all { it is Action.Wait || it is Action.ShowOnWidget } -> null
    isTrying -> "Trying…"
    isDone -> "Done"
    actions.size == 1 -> "Try"
    else -> "Try all"
}

/** One line about the last try. If it [hasMore], the whole output can be shown. */
internal data class TryNotice(val text: String, val isError: Boolean, val hasMore: Boolean) {
    /** Cut off only if the rest can be read with "Show". */
    val maxLines get() = if (hasMore) 1 else Int.MAX_VALUE
}

/** [problem] is what kept [actions] from being tried, and [output] what they printed. */
internal fun tryNotice(actions: List<Action>, problem: String?, output: List<JsBridge.OutputLine>?): TryNotice? {
    if (problem != null) return TryNotice(problem, isError = true, hasMore = false)
    // Only the user's own code prints something worth reading
    val line = output?.firstOrNull { it.isError }
        ?: output?.firstOrNull()?.takeIf { it.text != NO_OUTPUT && actions.any { action -> action is Action.RunCode } }
        ?: return null
    return TryNotice(line.text.substringBefore('\n'), line.isError, hasMore = true)
}

/** In a window as short as a phone on its side, the bar and the keyboard leave no room for the field. */
internal fun hidesBar(windowHeightDp: Int, isKeyboardOpen: Boolean) = isKeyboardOpen && windowHeightDp < 480

/** Try and Save, within reach of the thumb and above the keyboard. There is no Try without a [tryLabel]. */
@Composable
internal fun EditorBar(
    saveLabel: String,
    canSave: Boolean,
    onSave: () -> Unit,
    tryLabel: String?,
    canTry: Boolean,
    onTry: () -> Unit,
    notice: TryNotice?,
    onShow: () -> Unit
) {
    val density = LocalDensity.current
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    if (hidesBar(windowHeight.value.toInt(), WindowInsets.ime.getBottom(density) > 0)) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            notice?.let {
                Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        it.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.run { if (it.isError) error else onSurfaceVariant },
                        maxLines = it.maxLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    if (it.hasMore) TextButton(onClick = onShow) { Text("Show") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val size = Modifier.weight(1f).heightIn(min = 52.dp)
                if (tryLabel != null) {
                    // The default outline and grey text make it look turned off
                    OutlinedButton(
                        onClick = onTry,
                        enabled = canTry,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        border = ButtonDefaults.outlinedButtonBorder(canTry).copy(
                            brush = SolidColor(MaterialTheme.colorScheme.outline)
                        ),
                        modifier = size
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(tryLabel, Modifier.padding(start = 8.dp))
                    }
                }
                Button(onClick = onSave, enabled = canSave, modifier = size) { Text(saveLabel) }
            }
        }
    }
}
