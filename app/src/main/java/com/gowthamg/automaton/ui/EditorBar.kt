package com.gowthamg.automaton.ui

import com.gowthamg.automaton.Action
import com.gowthamg.automaton.JsBridge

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
internal data class TryNotice(val text: String, val isError: Boolean, val hasMore: Boolean)

/** [problem] is what kept [actions] from being tried, and [output] what they printed. */
internal fun tryNotice(actions: List<Action>, problem: String?, output: List<JsBridge.OutputLine>?): TryNotice? {
    if (problem != null) return TryNotice(problem, isError = true, hasMore = false)
    // Only the user's own code prints something worth reading
    val line = output?.firstOrNull { it.isError }
        ?: output?.firstOrNull()?.takeIf { actions.any { it is Action.RunCode } }
        ?: return null
    return TryNotice(line.text.substringBefore('\n'), line.isError, hasMore = true)
}
