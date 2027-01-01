package com.gowthamg.automaton.script

/** The last line of the function a script is put in to be read. An error shown on it isn't in the user's code. */
private const val CHECK_END = "}//automaton-end"
private const val SYNTAX_ERROR = "SyntaxError:"
private const val END_OF_INPUT = "Unexpected end of input"
private const val MAX_SHOWN_LINE = 120

/** What JavaScript says is wrong, and the line it shows with that, without saying which line it is. */
internal data class SyntaxMistake(val message: String, val sourceLine: String)

/** Null if the sandbox's [error] isn't about syntax. */
internal fun syntaxMistake(error: String): SyntaxMistake? {
    if (SYNTAX_ERROR !in error) return null
    val lines = error.substringAfter(SYNTAX_ERROR).lines()
    return SyntaxMistake(lines.first().trim(), lines.getOrElse(1) { "" }.trimEnd())
}

/** The code of a script that is nothing but one [Action.RunCode], or null. */
internal fun blockCode(script: String): String? =
    if (script.startsWith("{\n") && script.endsWith("\n}")) script.substring(2, script.length - 2) else null

/**
 * What keeps [code] from being JavaScript, with the number and text of the line if [withLine] and it can be told,
 * or null. [compile] reads a script without running it.
 */
internal suspend fun describeMistake(
    code: String,
    withLine: Boolean,
    compile: suspend (script: String) -> SyntaxMistake?
): String? {
    val start = "async function check() {\n"
    val mistake = compile("$start$code\n$CHECK_END") ?: return null
    if (!withLine || mistake.message == END_OF_INPUT) return mistake.message

    val lines = code.lines()
    suspend fun upTo(line: Int) = compile(start + lines.take(line).joinToString("\n"))
    var found: Int? = null
    if (mistake.sourceLine == CHECK_END) {
        // A } too many ends the function early, so that the code up to it is complete
        for (line in 1..lines.size) {
            if ('}' in lines[line - 1] && upTo(line) == null) {
                found = line
                break
            }
        }
        // Otherwise something is still open where the code ends
        if (found == null) return if (mistake.message == "Unexpected token '}'") END_OF_INPUT else mistake.message
    } else {
        val same = (1..lines.size).filter { lines[it - 1].trimEnd() == mistake.sourceLine }
        found = same.singleOrNull()
        // Of several such lines, it's the first where the code so far already has the mistake
        if (found == null) {
            for (line in same) {
                if (upTo(line) == mistake) {
                    found = line
                    break
                }
            }
        }
    }
    val line = found ?: return mistake.message
    return "Line $line: ${mistake.message}\n${lines[line - 1].trim().take(MAX_SHOWN_LINE)}"
}
