package com.gowthamg.automaton

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.json.JSONArray
import org.junit.Test

class ScriptActionsTest {

    @Test
    fun linksNeedASchemeThatIsSafeToOpen() {
        assertEquals("https", linkScheme(" HTTPS://example.com "))
        assertEquals("geo", linkScheme("geo:0,0?q=London"))
        listOf(
            "example.com", "", "https:", "file:///sdcard/a", "Intent://x#Intent;end",
            "content://com.example/1", "javascript:alert(1)"
        ).forEach { url ->
            assertThrows(url, IllegalArgumentException::class.java) { linkScheme(url) }
        }
    }

    @Test
    fun volumeIsAPercentageOfTheSteps() {
        assertEquals(0, volumeStep(0, min = 0, max = 15))
        assertEquals(8, volumeStep(50, min = 0, max = 15))
        assertEquals(15, volumeStep(100, min = 0, max = 15))
        assertEquals("alarms can't be silent", 1, volumeStep(0, min = 1, max = 7))
        assertThrows(IllegalArgumentException::class.java) { volumeStep(101, min = 0, max = 15) }
        assertThrows(IllegalArgumentException::class.java) { volumeStep(-1, min = 0, max = 15) }
    }

    @Test
    fun questionsHaveOneToThreeButtons() {
        assertEquals(listOf("Yes", "No"), questionButtons(JSONArray(listOf(" Yes", "No"))))
        listOf(emptyList(), listOf("Yes", " "), listOf("1", "2", "3", "4")).forEach { labels ->
            assertThrows("$labels", IllegalArgumentException::class.java) { questionButtons(JSONArray(labels)) }
        }
    }

    @Test
    fun widgetTextIsOneShortLine() {
        assertEquals("Rain 60%", cleanWidgetText("  Rain\n 60% "))
        assertEquals(100, cleanWidgetText("a".repeat(500)).length)
    }

    @Test
    fun widgetTextGivesWayToWhatMattersMore() {
        val rain = Automation(id = "rain", name = "Rain", triggers = listOf(Trigger.Manual), script = "")
        fun liveText(
            automation: Automation = rain, text: String = "60%", running: List<String> = emptyList(), success: Boolean = true
        ) = runStates(
            listOf(automation), running, listOf(RunRecord("run", "rain", "Rain", 0, success, "")), mapOf("rain" to text)
        ).single().liveText

        assertEquals("60%", liveText())
        assertNull(liveText(text = ""))
        assertNull(liveText(running = listOf("rain")))
        assertNull(liveText(success = false))
        assertNull(liveText(rain.copy(enabled = false)))
    }
}
