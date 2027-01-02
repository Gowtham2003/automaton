package com.gowthamg.automaton.model

import com.gowthamg.automaton.plugin.restoredOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SetupTest {

    private val unscanned = Trigger.Nfc("", "")

    private fun routine(vararg triggers: Trigger) =
        Automation(name = "x", triggers = triggers.toList(), script = "")

    @Test
    fun `only a trigger that could never fire lacks something`() {
        assertEquals(
            listOf("an NFC tag", "a location", "an app or words"),
            listOf(unscanned, Trigger.Sun(SunEvent.SUNSET, 0, null, null), Trigger.AppNotification("", " "))
                .map { it.missing }
        )
        assertEquals(
            listOf(null, null, null, null),
            listOf(
                Trigger.Manual, Trigger.Nfc("04", ""), Trigger.Sun(SunEvent.SUNSET, 0, 12.0, 77.0),
                Trigger.AppNotification("", "word")
            ).map { it.missing }
        )
    }

    @Test
    fun `a routine that puts things back needs to know when a time ends`() {
        val automation = routine(Trigger.DailyTime(22, 0))
        assertEquals(emptyList<String>(), automation.missingSetup())
        assertEquals(listOf("an end time"), automation.copy(putBack = true).missingSetup())
    }

    @Test
    fun `settings and triggers are both listed, each once`() {
        val automation = routine(unscanned, Trigger.Manual, unscanned)
            .copy(settings = listOf(Setting("k", SettingType.TEXT, "Server")))
        assertEquals(listOf("Server", "an NFC tag"), automation.missingSetup())
        assertEquals(emptyList<String>(), routine(Trigger.Manual).missingSetup())
    }

    @Test
    fun `a restored routine whose trigger can never fire stays off`() {
        assertFalse(routine(unscanned).restoredOver(null).enabled)
    }

    @Test
    fun `notification and calendar triggers need their permissions, and so does a calendar condition`() {
        assertEquals(
            setOf(Permission.READ_NOTIFICATIONS, Permission.CALENDAR),
            permissionsNeededBy(listOf(Trigger.AppNotification("a", ""), Trigger.CalendarEvent()), NO_CONDITIONS)
        )
        assertEquals(
            setOf(Permission.CALENDAR),
            permissionsNeededBy(
                listOf(Trigger.Manual), Condition.Group(any = false, listOf(Condition.CalendarEvent()))
            )
        )
        assertEquals(emptySet<Permission>(), permissionsNeededBy(listOf(Trigger.Manual), NO_CONDITIONS))
    }

    @Test
    fun `a text trigger is set up with a sender, words or any message`() {
        assertEquals("a sender or words", Trigger.TextMessage().missing)
        assertEquals(null, Trigger.TextMessage(any = true).missing)
        assertEquals(null, Trigger.TextMessage(words = "rent").missing)
        assertEquals(setOf(Permission.SMS), permissionsNeededBy(listOf(Trigger.TextMessage(any = true)), NO_CONDITIONS))
    }
}
