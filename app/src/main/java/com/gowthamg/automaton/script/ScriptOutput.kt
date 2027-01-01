package com.gowthamg.automaton.script

/** All that is kept of one run's output: it is saved in the run log, which is loaded whole. */
internal const val MAX_OUTPUT = 10_000

/** Room for the first error when the output is already full. */
private const val ERROR_ROOM = 500

/** The lines a run produced, up to [MAX_OUTPUT] characters. */
internal class ScriptOutput {
    private val lines = mutableListOf<JsBridge.OutputLine>()
    private var length = 0
    private var isCut = false

    fun lines(): List<JsBridge.OutputLine> = lines.toList()

    fun add(text: String, isError: Boolean) {
        // Without any error a failed run would count as successful
        val isFirstError = isError && lines.none { it.isError }
        val room = maxOf(MAX_OUTPUT - length, if (isFirstError) ERROR_ROOM else 0)
        // Each line counts as at least one character, so empty lines can't pile up
        if (text.length < room) {
            lines.add(JsBridge.OutputLine(text, isError))
            length += text.length + 1
            return
        }
        if (room > 0) lines.add(JsBridge.OutputLine(text.take(room), isError))
        length = MAX_OUTPUT
        if (!isCut) lines.add(JsBridge.OutputLine("(the rest of the output wasn't kept)", false))
        isCut = true
    }
}
