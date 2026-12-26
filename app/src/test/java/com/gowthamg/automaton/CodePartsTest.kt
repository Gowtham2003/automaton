package com.gowthamg.automaton

import com.gowthamg.automaton.ui.CodeKind
import com.gowthamg.automaton.ui.codeParts
import org.junit.Assert.assertEquals
import org.junit.Test

class CodePartsTest {

    private fun parts(code: String) = codeParts(code).map { it.kind to code.substring(it.range) }

    @Test
    fun `tells keywords, strings and comments apart`() = assertEquals(
        listOf(
            CodeKind.KEYWORD to "const", CodeKind.KEYWORD to "await", CodeKind.STRING to "'https://a.b'",
            CodeKind.COMMENT to "// don't"
        ),
        parts("const a = await fetch('https://a.b'); // don't")
    )

    @Test
    fun `names that contain a keyword are not keywords`() =
        assertEquals(emptyList<Any>(), parts("format(info, news, a.in, \$if, returned)"))

    @Test
    fun `an open string ends with its line, but a template goes on`() {
        assertEquals(listOf(CodeKind.STRING to "'it", CodeKind.KEYWORD to "return"), parts("'it\nreturn"))
        assertEquals(listOf(CodeKind.STRING to "`a\nreturn"), parts("`a\nreturn"))
    }

    @Test
    fun `an escaped quote doesn't end a string`() =
        assertEquals(listOf(CodeKind.STRING to "'don\\'t'"), parts("'don\\'t'"))

    @Test
    fun `comments can span lines and stay open`() {
        assertEquals(listOf(CodeKind.COMMENT to "/* a\n* b */", CodeKind.KEYWORD to "let"), parts("/* a\n* b */ let"))
        assertEquals(listOf(CodeKind.COMMENT to "/* let"), parts("/* let"))
    }

    @Test
    fun `very long strings and comments work`() {
        val long = "x".repeat(200_000)
        assertEquals(CodeKind.STRING, codeParts("'$long'").single().kind)
        assertEquals(CodeKind.COMMENT, codeParts("/*$long*/").single().kind)
    }
}
