package com.gowthamg.automaton.model

import com.gowthamg.automaton.store.AutomationJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTest {

    @Test
    fun findsTheFirstLinkInSharedText() {
        assertEquals("https://youtu.be/abc?si=1", firstLink("https://youtu.be/abc?si=1"))
        assertEquals("https://example.com/a", firstLink("Look at this: https://example.com/a, then http://b.com"))
        assertEquals("http://example.com", firstLink("(see http://example.com)."))
        assertEquals("HTTPS://Example.com/", firstLink("\"Quote\"\nHTTPS://Example.com/"))
        assertEquals("", firstLink("no link, not even example.com"))
    }

    @Test
    fun keepsBracketsThatBelongToTheLink() {
        assertEquals(
            "https://en.wikipedia.org/wiki/Pulse_(signal)",
            firstLink("https://en.wikipedia.org/wiki/Pulse_(signal)")
        )
    }

    @Test
    fun givesScriptsTheTextLinkAndTitle() {
        val data = sharedData("Read https://example.com", "A page")
        assertEquals("Read https://example.com", data.getString("text"))
        assertEquals("https://example.com", data.getString("url"))
        assertEquals("A page", data.getString("title"))
    }

    @Test
    fun onlyEnabledAutomationsWithTheTriggerTakeShares() {
        val saver = Automation(name = "Save", triggers = listOf(Trigger.Manual, Trigger.Share), script = "")
        assertTrue(saver.takesShares)
        assertFalse(saver.copy(enabled = false).takesShares)
        assertFalse(saver.copy(triggers = listOf(Trigger.Manual)).takesShares)
    }

    @Test
    fun everyTriggerTypeIsSaved() {
        assertEquals(TRIGGER_TYPES, AutomationJson.decodeTriggers(AutomationJson.encodeTriggers(TRIGGER_TYPES)))
    }
}
