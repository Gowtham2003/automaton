package com.gowthamg.automaton.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuestionsTest {

    @Test
    fun anEmptyReplyIsNoAnswer() {
        assertNull(replyText(null))
        assertNull(replyText("  \n"))
        assertEquals("Milk", replyText(" Milk "))
    }

    @Test
    fun aLongReplyIsCutShort() {
        assertEquals("a".repeat(1_000), replyText("a".repeat(5_000)))
        assertEquals("a".repeat(999), replyText("a".repeat(999) + "\uD83D\uDE00"))
    }
}
