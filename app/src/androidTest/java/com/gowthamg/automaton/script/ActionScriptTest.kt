package com.gowthamg.automaton.script

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.MediaCommand
import com.gowthamg.automaton.model.SoundMode
import com.gowthamg.automaton.model.VolumeType
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.ui.common.appName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Runs what [toScript] writes in the real sandbox, but only actions that change nothing on the phone. */
@RunWith(AndroidJUnit4::class)
class ActionScriptTest {

    private fun run(script: String, data: JSONObject = JSONObject()): String = withManager { manager ->
        val context = JSONObject().put("trigger", data).put("settings", JSONObject()).put("appOpen", true)
        manager.runScript(script, context).joinToString("\n") { it.text }
    }

    private fun <T> withManager(block: suspend (TriggerManager) -> T): T = runBlocking {
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            val manager = TriggerManager(InstrumentationRegistry.getInstrumentation().targetContext, scope)
            try {
                block(manager)
            } finally {
                manager.close()
                scope.cancel()
            }
        }
    }

    @Test
    fun everyActionIsValidJavaScript() {
        val actions = listOf(
            Action.Notify("{battery}%", "a"), Action.Alarm("a", ""), Action.Speak("a"), Action.Ask("a"),
            Action.ShowOnWidget(""), Action.SetSound(SoundMode.SILENT), Action.DoNotDisturb(true),
            Action.SetVolume(VolumeType.RING, 40), Action.Torch(true), Action.Vibrate, Action.OpenApp("a"),
            Action.ControlMedia(MediaCommand.PAUSE), Action.SetBrightness(null), Action.SetScreenTimeout(30),
            Action.OpenLink("https://example.com/{text}"), Action.CopyText("{link} {date}"), Action.Wait(5), Action.RunRoutine("a"),
            Action.RunCode("const info = await getDeviceInfo(); // a", ""), Action.RunCode("const info = 1;", ""),
            Action.SetWallpaper("https://example.com/{text}", WallpaperScreen.BOTH)
        )
        // Defined but never called
        assertEquals("ok", run("const all = async () => {\n${actions.toScript()}\n};\nconsole.log('ok');"))
    }

    @Test
    fun textArrivesExactlyAsWritten() {
        val text = "it's \"quoted\" \\ \${x} ` \\n\nnext\u2028line 😀 {other}"
        // showOnWidget only prints its text when there is no widget, as in the Playground
        assertEquals("On the widget: $text", run(listOf(Action.ShowOnWidget(text)).toScript()))
    }

    @Test
    fun returnInCodeStopsTheRoutineButAnIfDoesNot() {
        fun around(code: String) = run(
            listOf(Action.ShowOnWidget("a"), Action.RunCode(code, ""), Action.ShowOnWidget("b")).toScript()
        )
        assertEquals("On the widget: a", around("if (true) return;"))
        assertEquals("On the widget: a\nOn the widget: b", around("if (false) { console.log('skipped'); }"))
    }

    @Test
    fun mistakesInCodeAreFoundWithoutRunningIt() = withManager { manager ->
        suspend fun problem(vararg actions: Action) = manager.syntaxProblem(actions.toList().toScript())
        assertNull(problem(Action.RunCode("const a = await fetch('x'); if (!a.ok) return; missing(); // end", "")))
        assertEquals("Unexpected end of input", problem(Action.RunCode("if (true) {", "")))
        assertNotNull(problem(Action.RunCode("toast('a", "")))
        assertNotNull(problem(Action.RunCode("const a = 1; const a = 2;", "")))
        // Each is fine by itself
        val code = Action.RunCode("var info = 1;", "")
        assertNull(problem(code))
        assertNotNull(problem(code, Action.Speak("{battery}")))
    }

    @Test
    fun placeholdersComeFromTheTriggerOrAreEmpty() {
        val script = listOf(Action.ShowOnWidget("{app}: {text}")).toScript()
        assertEquals("On the widget: Mail: Hi", run(script, JSONObject().put("appName", "Mail").put("text", "Hi")))
        assertEquals("On the widget: : ", run(script))
    }
}
