package com.gowthamg.automaton

import com.gowthamg.automaton.ui.TryNotice
import com.gowthamg.automaton.ui.hidesBar
import com.gowthamg.automaton.ui.tryLabel
import com.gowthamg.automaton.ui.tryNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorBarTest {

    private val torch = Action.Torch(true)
    private val code = Action.RunCode("console.log(1)", "")

    private fun line(text: String, isError: Boolean = false) = JsBridge.OutputLine(text, isError)

    @Test
    fun `try is named after how many actions there are`() {
        assertNull(tryLabel(emptyList(), isTrying = false, isDone = false))
        assertEquals("Try", tryLabel(listOf(torch), isTrying = false, isDone = false))
        assertEquals("Try all", tryLabel(listOf(torch, code), isTrying = false, isDone = false))
        assertEquals("Trying…", tryLabel(listOf(torch), isTrying = true, isDone = true))
        assertEquals("Done", tryLabel(listOf(torch), isTrying = false, isDone = true))
    }

    @Test
    fun `there is nothing to try if nothing would be seen`() {
        assertNull(tryLabel(listOf(Action.Wait(5), Action.ShowOnWidget("a")), isTrying = false, isDone = false))
        assertEquals("Try all", tryLabel(listOf(Action.Wait(5), torch), isTrying = false, isDone = false))
    }

    @Test
    fun `the bar makes way for the keyboard only in a short window`() {
        assertTrue(hidesBar(windowHeightDp = 411, isKeyboardOpen = true))
        assertFalse(hidesBar(windowHeightDp = 411, isKeyboardOpen = false))
        assertFalse(hidesBar(windowHeightDp = 914, isKeyboardOpen = true))
    }

    @Test
    fun `a problem comes before the output`() {
        assertEquals(
            TryNotice("Fill in every action first", isError = true, hasMore = false),
            tryNotice(listOf(torch), "Fill in every action first", listOf(line("x", isError = true)))
        )
    }

    @Test
    fun `a failure shows its first line and offers the rest`() {
        assertEquals(
            TryNotice("No camera", isError = true, hasMore = true),
            tryNotice(listOf(torch), null, listOf(line("ok"), line("No camera\nat line 2", isError = true)))
        )
    }

    @Test
    fun `a message with nothing more to show is not cut off`() {
        assertEquals(Int.MAX_VALUE, tryNotice(listOf(torch), "Fill in every action first", null)?.maxLines)
        assertEquals(1, tryNotice(listOf(code), null, listOf(line("1")))?.maxLines)
    }

    @Test
    fun `code that prints nothing says nothing`() {
        assertNull(tryNotice(listOf(code), null, listOf(line(NO_OUTPUT))))
    }

    @Test
    fun `only code has output worth reading`() {
        assertEquals(TryNotice("1", isError = false, hasMore = true), tryNotice(listOf(code), null, listOf(line("1"))))
        assertNull(tryNotice(listOf(torch), null, listOf(line("1"))))
        assertNull(tryNotice(listOf(code), null, emptyList()))
        assertNull(tryNotice(listOf(torch), null, null))
    }
}
