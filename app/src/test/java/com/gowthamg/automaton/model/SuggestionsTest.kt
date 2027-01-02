package com.gowthamg.automaton.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SuggestionsTest {

    @Test
    fun `ideas have nothing wrong but an app to choose`() = IDEAS.forEach { idea ->
        assertNull(idea.name, idea.actions.problem())
        idea.actions.filter { it != Action.OpenApp("") }.forEach { assertNull(idea.name, it.problem()) }
        assertEquals(idea.conditions, idea.conditions.cleaned())
    }

    @Test
    fun `starter ideas can be saved as they are`() {
        assertEquals(
            listOf("Silence at night", "Unplug reminder", "Torch for a minute", "Read shared text aloud"),
            STARTER_IDEAS.map { it.name }
        )
        STARTER_IDEAS.forEach { assertNull(it.name, it.actions.problem()) }
        STARTER_IDEAS.forEach { assertNotNull(it.name, it.summary) }
        // Four tiles in four colours
        assertEquals(4, STARTER_IDEAS.map { it.trigger::class }.distinct().size)
    }
}
