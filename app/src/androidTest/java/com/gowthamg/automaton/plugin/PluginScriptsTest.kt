package com.gowthamg.automaton.plugin

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.script.runBridgeScript
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What the bundled plugins do when something goes wrong. */
@RunWith(AndroidJUnit4::class)
class PluginScriptsTest {

    private val reached = mutableListOf<String>()
    private val details = mutableListOf<String>()

    /** A bundled plugin's script, with what it would get from the app written in. */
    private fun plugin(id: String, settings: String, trigger: String): String = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        OfficialPlugins.load(context).single { it.info.id == "com.gowthamg.automaton.$id" }.script
            .replace("atm.context.settings", "($settings)").replace("atm.context.trigger", "($trigger)")
    }

    private fun run(script: String) = runBridgeScript(script, reached = reached, details = details)

    /** What the last run left saved under [key], as JSON. */
    private fun saved(key: String) = run("console.log(JSON.stringify(await atm.storage.get('$key', null)))").single().text

    @Test
    fun theReadingListIsKeptIfItCannotBeCopied() {
        run("await atm.storage.set('list', ['x'.repeat(200000)]);")
        run(plugin("reading-list", "{clear: true}", "{type: 'manual'}"))
        val length = run("console.log((await atm.storage.get('list', [])).length)").single().text
        run("await atm.storage.delete('list');")
        assertEquals("1", length)
        assertEquals(emptyList<String>(), details)
    }

    @Test
    fun aNightThatCouldNotBeSilencedIsNotRemembered() {
        run("await atm.storage.delete('silencedBy'); await atm.storage.delete('times');")
        val lines = run(
            plugin("quiet-nights", "{mode: 'Do Not Disturb'}", "{type: 'dailyTime', hour: 22, minute: 0}")
        )
        assertTrue(lines.toString(), lines.any { it.isError })
        assertEquals(lines.toString(), false, lines.any { it.text.startsWith("Quiet for the night") })
        assertEquals("null", saved("silencedBy"))
    }

    @Test
    fun anAddressOfAProjectWorksWithoutItsScheme() {
        for (address in listOf("github.com/owner/name", "www.github.com/owner/name", "https://github.com/owner/name#readme")) {
            val script = plugin("release-watch", "{project: '$address'}", "{}").substringBefore("const response") +
                "console.log(project)"
            assertEquals(address, "owner/name", run(script).single().text)
        }
    }

    @Test
    fun aBlankNameStillCountsSomething() {
        run("await atm.storage.delete('tally');")
        run(plugin("tally", "{what: ' '}", "{type: 'manual'}"))
        assertEquals(listOf("toast:Count: 1"), details)
    }

    @Test
    fun aPhoneStartBringsTheTallyUpToDateWithoutCounting() {
        run("await atm.storage.delete('tally');")
        run(plugin("tally", "{what: 'Water'}", "{type: 'start'}"))
        assertEquals(emptyList<String>(), details)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tally = runBlocking { OfficialPlugins.load(context) }.single { it.info.id.endsWith(".tally") }
        assertTrue(tally.triggers.toString(), tally.triggers.any { it == Trigger.PhoneStart })
    }

    @Test
    fun whatARedirectDroppedIsNotReportedAsSent() {
        // As a server does that answers a POST with a redirect: following it would leave the body behind
        val server = "(async (address, options) => options.redirect === 'manual' " +
            "? { status: 302, ok: false } : { status: 200, ok: true })"
        val script = plugin("send-to-server", "{address: 'https://example.com', format: 'JSON'}", "{type: 'manual'}")
            .replace("atm.http.post", server)
        val lines = run(script)
        assertTrue(lines.toString(), lines.single().isError)
        assertEquals(emptyList<String>(), details)
    }

    @Test
    fun aPageTooBigToReadIsNotASiteThatIsDown() {
        run("await atm.storage.delete('down');")
        val tooBig = "(async () => { throw new Error('The response is larger than 5 MB') })"
        val script = plugin("website-check", "{address: 'https://example.com'}", "{}").replace("atm.http.get", tooBig)
        val lines = run(script)
        assertEquals(lines.toString(), listOf("example.com: Up", "On the widget: Up"), lines.map { it.text })
        assertEquals(emptyList<String>(), details)
    }
}
