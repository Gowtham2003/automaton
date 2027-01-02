package com.gowthamg.automaton.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * "Display over other apps" is asked for only to open apps and links from the background. Nothing may draw
 * with it: a change that has to must say so to the user first.
 */
class NoOverlayTest {

    private val drawing = Regex("""TYPE_APPLICATION_OVERLAY|TYPE_SYSTEM_\w+|TYPE_PHONE\b|\bWindowManager\b|\baddView\(""")

    @Test
    fun `the app never draws over other apps`() {
        val sources = File("src/main").walk().filter { it.extension == "kt" || it.extension == "java" }.toList()
        assertTrue("No sources found", sources.isNotEmpty())
        assertEquals(emptyList<String>(), sources.filter { drawing.containsMatchIn(it.readText()) }.map { it.path })
    }
}
