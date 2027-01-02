package com.gowthamg.automaton.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpensOnlyByTapTest {

    private val plugin = Permissions(
        setOf("example.com", "*.example.org", "http://nas.local"), granted = setOf(Permission.OPEN)
    )

    private fun byTap(
        permissions: Permissions? = plugin,
        opensWithoutTap: Boolean = false,
        link: String? = null,
        event: String? = Trigger.NetworkChange.displayName,
        inForeground: Boolean = false
    ) = opensOnlyByTap(permissions, opensWithoutTap, link, event, inForeground)

    @Test
    fun `a plugin run by a trigger waits for a tap`() {
        assertTrue(byTap())
        assertTrue(byTap(event = EVENT_ROUTINE))
        assertTrue(byTap(event = null))
    }

    @Test
    fun `the user's own routines open anything directly`() {
        assertFalse(byTap(permissions = null))
        assertFalse(byTap(permissions = null, link = "https://anywhere.com"))
    }

    @Test
    fun `the switch lets a plugin open apps directly`() {
        assertFalse(byTap(opensWithoutTap = true))
    }

    @Test
    fun `with the switch on, only links to the plugin's websites open directly`() {
        listOf(
            "https://example.com/a?b=c", "HTTPS://Example.com", "https://a.example.org", "http://nas.local/x",
            " https://example.com "
        ).forEach { assertFalse(it, byTap(opensWithoutTap = true, link = it)) }
        listOf(
            "https://evil.com/?data=1", "http://example.com", "https://example.com.evil.com",
            "https://user@example.com", "https://evil.com\\@example.com", "https://evil.com\t.example.org",
            "https://evil.com%2f.example.org", "mailto:a@example.com", "spotify:track:1", "not a link"
        ).forEach { assertTrue(it, byTap(opensWithoutTap = true, link = it)) }
    }

    @Test
    fun `a plugin allowed to connect anywhere may open any website`() {
        val anywhere = plugin.copy(network = setOf("*"))
        assertFalse(byTap(anywhere, opensWithoutTap = true, link = "https://anywhere.com"))
    }

    @Test
    fun `a run the user just started opens directly`() {
        SEEN_EVENTS.forEach { assertFalse(it, byTap(event = it, link = "https://evil.com")) }
    }

    @Test
    fun `nothing waits for a tap while the app is on screen`() {
        assertFalse(byTap(inForeground = true, link = "https://evil.com"))
    }
}
