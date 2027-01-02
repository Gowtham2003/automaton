package com.gowthamg.automaton.ui.editor

import androidx.compose.runtime.saveable.SaverScope
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.IDEAS
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.SunEvent
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.ui.action.ACTIONS_PROBLEM
import com.gowthamg.automaton.ui.common.Draft
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorFormTest {

    private val torch = Action.Torch(on = true)

    private fun form(automation: Automation? = null, newScript: String? = null, isSetup: Boolean = false) =
        EditorForm(automation, newScript, isSetup, routineIds = emptySet())

    private fun EditorForm.add(trigger: Trigger) = triggers.add(Draft(trigger, isOpen = false))

    private fun EditorForm.add(action: Action) = actionDrafts.add(Draft(action, isOpen = false))

    private fun EditorForm.problem(suggestedName: String? = null) =
        (save(suggestedName) as SaveAttempt.Wrong).problem

    private fun EditorForm.saved(suggestedName: String? = null) =
        save(suggestedName) as SaveAttempt.Ready

    private val routine = Automation(
        name = "Torch", triggers = listOf(Trigger.Manual), script = listOf(torch).toScript(), actions = listOf(torch)
    )

    @Test
    fun `problems are reported in the order of the form`() {
        val form = form(newScript = "atm.notify.toast('hi')")
        assertEquals(NAME_PROBLEM, form.problem("ignored for code"))
        assertTrue(form.showProblems)
        form.name = "Hi"
        assertEquals(TRIGGERS_PROBLEM, form.problem())
    }

    @Test
    fun `a trigger that could never fire is opened`() {
        val form = form()
        form.add(Trigger.Nfc("", ""))
        assertEquals(form.triggers[0], form.problem("Name"))
        assertTrue(form.triggers[0].isOpen)
    }

    @Test
    fun `a routine of actions needs one and can do without a name`() {
        val form = form()
        form.add(Trigger.Manual)
        assertEquals(ACTIONS_PROBLEM, form.problem("Suggested"))
        form.add(torch)
        val saved = form.saved("Suggested").automation
        assertEquals("Suggested", saved.name)
        assertEquals(listOf(torch).toScript(), saved.script)
        assertTrue(saved.enabled)
    }

    @Test
    fun `typed spaces are trimmed and repeated triggers saved once`() {
        val form = form()
        form.name = " Home "
        form.add(Trigger.Wifi("home ", connected = true))
        form.add(Trigger.Wifi("home", connected = true))
        form.add(torch)
        val saved = form.saved().automation
        assertEquals("Home", saved.name)
        assertEquals(listOf(Trigger.Wifi("home", connected = true)), saved.triggers)
    }

    @Test
    fun `editing keeps the routine's identity and whether it is on, unless it is being set up`() {
        val off = routine.copy(enabled = false)
        val saved = form(off).saved().automation
        assertEquals(off.id, saved.id)
        assertFalse(saved.enabled)
        assertTrue(form(off, isSetup = true).saved().automation.enabled)
    }

    @Test
    fun `only a real change counts as an edit`() {
        val form = form(routine)
        assertFalse(form.hasEdits)
        form.name = "Other"
        assertTrue(form.hasEdits)
        form.name = "Torch"
        assertFalse(form.hasEdits)
    }

    @Test
    fun `a saved secret is kept while its field is empty`() {
        val automation = routine.copy(
            settings = listOf(Setting("key", SettingType.SECRET, "Key")), settingValues = mapOf("key" to "encrypted")
        )
        val kept = form(automation).saved()
        assertEquals("encrypted", kept.automation.settingValues["key"])
        assertEquals(emptyMap<String, String>(), kept.secrets)
        val typed = form(automation).apply { secrets["key"] = "new" }.saved()
        assertEquals(mapOf("key" to "new"), typed.secrets)
    }

    @Test
    fun `code the user wrote isn't replaced without asking`() {
        val form = form()
        form.add(torch)
        form.switchToCode()
        assertEquals(listOf(torch).toScript(), form.script)
        assertTrue(form.switchToActions())
        form.switchToCode()
        form.script = "atm.notify.toast('mine')"
        assertFalse(form.switchToActions())
        assertFalse(form.usesActions)
        form.replaceCode()
        assertTrue(form.usesActions)
    }

    @Test
    fun `an untouched idea has nothing to lose`() {
        val idea = IDEAS.first()
        val form = EditorForm(null, null, false, emptySet(), newIdea = idea)
        form.useNewIdea()
        assertEquals(idea, form.chosenIdea)
        assertTrue(form.showsIdeas)
        assertFalse(form.hasEdits)
        form.name = "Mine"
        assertTrue(form.hasEdits)
        assertFalse(form.showsIdeas)
    }

    @Test
    fun `code with a mistake in it is found and opened`() = runBlocking {
        val form = form()
        form.add(Action.RunCode("(", "Broken"))
        val wrong = form.findSyntaxProblem { "Unexpected end" }
        assertEquals(form.actionDrafts[0], wrong)
        assertTrue(form.actionDrafts[0].isOpen)
        assertEquals(1, form.syntaxProblems.size)
        assertNull(form.findSyntaxProblem { null })
    }

    @Test
    fun `the form survives being saved and restored, without its secrets`() {
        val form = form()
        form.name = "Kept"
        form.add(Trigger.Manual)
        form.add(torch)
        form.actionDrafts[0].isOpen = true
        form.secrets["key"] = "secret"
        val saver = EditorForm.saver { form() }
        val saved = with(saver) { SaverScope { true }.save(form) }
        assertNotNull(saved)
        assertFalse(saved.toString().contains("secret"))
        val restored = saver.restore(saved!!)!!
        assertEquals("Kept", restored.name)
        assertEquals(listOf(Trigger.Manual), restored.chosenTriggers)
        assertEquals(listOf(torch), restored.actions)
        assertTrue(restored.actionDrafts[0].isOpen)
        assertTrue(restored.secrets.isEmpty())
    }

    private val night = Trigger.DailyTime(22, 0, until = 420)

    @Test
    fun `with the switch on a time needs an end`() {
        val form = form()
        form.add(Trigger.DailyTime(22, 0))
        form.add(torch)
        form.putBack = true
        assertEquals(form.triggers[0], form.problem("Name"))
        assertTrue(form.triggers[0].isOpen)
    }

    @Test
    fun `with the switch off the ends are not saved`() {
        val form = form()
        form.add(night)
        form.add(Trigger.Sun(SunEvent.SUNSET, 0, 1.0, 2.0, untilOffset = 10))
        form.add(torch)
        val saved = form.saved("Name").automation
        assertEquals(
            listOf(Trigger.DailyTime(22, 0), Trigger.Sun(SunEvent.SUNSET, 0, 1.0, 2.0)), saved.triggers
        )
        assertFalse(saved.putBack)
    }

    @Test
    fun `a sun trigger ends right at the other event unless shifted`() {
        val form = form()
        form.add(Trigger.Sun(SunEvent.SUNSET, 0, 1.0, 2.0))
        form.add(torch)
        form.putBack = true
        assertEquals(0, (form.saved("Name").automation.triggers[0] as Trigger.Sun).untilOffset)
    }

    @Test
    fun `the switch is only for triggers that can end`() {
        val form = form()
        form.add(Trigger.Share)
        form.add(torch)
        form.putBack = true
        assertFalse(form.showsPutBack)
        assertFalse(form.saved("Name").automation.putBack)
        form.add(night)
        assertTrue(form.showsPutBack)
        assertTrue(form.saved("Name").automation.putBack)
    }

    @Test
    fun `changing the switch is an edit that survives being restored`() {
        val form = form(routine.copy(triggers = listOf(night)))
        assertFalse(form.hasEdits)
        form.putBack = true
        assertTrue(form.hasEdits)
        val saver = EditorForm.saver { form(routine.copy(triggers = listOf(night))) }
        val bundle = with(saver) { SaverScope { true }.save(form)!! }
        assertTrue(saver.restore(bundle)!!.putBack)
    }

    @Test
    fun `ideas that stay changed use the switch`() {
        val silence = IDEAS.first { it.name == "Silence at night" }
        assertEquals(night, silence.trigger)
        assertTrue(IDEAS.first { it.name == "Vibrate at work" }.putBack)
        val form = form()
        form.use(silence)
        assertTrue(form.putBack)
        assertEquals(silence, form.chosenIdea)
        form.use(IDEAS.first { it.name == "Read shared text aloud" })
        assertFalse(form.putBack)
    }

}
