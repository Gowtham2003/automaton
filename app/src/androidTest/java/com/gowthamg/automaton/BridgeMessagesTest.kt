package com.gowthamg.automaton

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gowthamg.automaton.script.SCRIPT_FUNCTIONS
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Messages a script can post itself, with arguments missing or of the wrong type. The script isn't
 * restricted, so nothing here may be something that would be carried out.
 */
@RunWith(AndroidJUnit4::class)
class BridgeMessagesTest {

    /** Every method, with arguments that are refused. */
    private val cases = mapOf(
        "http.request" to listOf("{}", "{url: 5}", "{url: []}"),
        "device.info" to emptyList(),  // takes no arguments
        "sound.getVolume" to listOf("{}", "{stream: 5}"),
        "sound.getMode" to emptyList(),  // these five take no arguments
        "sound.getDoNotDisturb" to emptyList(),
        "display.getBrightness" to emptyList(),
        "display.getTimeout" to emptyList(),
        "network.wifiName" to emptyList(),
        "calendar.events" to listOf("{hours: 0}", "{hours: 'soon'}", "{hours: 10000}"),
        "calendar.add" to listOf("{}", "{title: 't'}", "{title: 't', startTime: 'now'}"),
        "time.sleep" to listOf("{}", "{ms: 'soon'}", "{ms: []}"),
        "speech.say" to listOf("{}"),
        "display.setWallpaper" to listOf("{}", "{url: 'u'}", "{screen: 'both'}", "{url: 'u', screen: 'top'}"),
        "ask.choice" to listOf(
            "{}", "{buttons: ['a'], text: ''}", "{question: 'q', text: ''}",
            "{question: 'q', buttons: 'a', text: ''}", "{question: 'q', buttons: [], text: ''}",
            "{question: 'q', buttons: ['a']}"
        ),
        "ask.text" to listOf("{}", "{question: 'q'}", "{text: ''}"),
        "media.nowPlaying" to emptyList(),  // takes no arguments
        "media.play" to emptyList(),
        "media.pause" to emptyList(),
        "media.next" to emptyList(),
        "media.previous" to emptyList(),
        "storage.get" to listOf("{}"),
        "storage.set" to listOf("{}", "{key: 'k'}", "{value: 'v'}"),
        "storage.delete" to listOf("{}"),
        "storage.keys" to emptyList(),
        "base64.encode" to listOf("{}", "{text: 5, urlSafe: false}", "{text: 't', urlSafe: 'x'}"),
        "base64.decode" to listOf("{}", "{data: '!'}"),
        "crypto.hash" to listOf("{}", "{text: 't', algorithm: 'x', encoding: 'hex'}"),
        "crypto.hmac" to listOf("{}", "{message: 'm', keyEncoding: 'text', algorithm: 'sha256', encoding: 'hex'}"),
        "crypto.randomBytes" to listOf("{}", "{count: 0, encoding: 'hex'}"),
        "crypto.randomUUID" to emptyList(),
        "notify.toast" to listOf("{}"),
        "notify.show" to listOf("{}", "{title: 't'}", "{text: 'b'}"),
        "notify.remove" to listOf("{}"),
        "device.vibrate" to listOf("{}", "{ms: 'long'}", "{ms: []}"),
        "alarm.ring" to listOf("{}", "{title: 't'}", "{text: 'b'}"),
        "sound.setVolume" to listOf("{}", "{percent: 50}", "{percent: 'loud', stream: 'media'}", "{percent: -1, stream: 5}"),
        "sound.setMode" to listOf("{}", "{mode: 5}"),
        "sound.setDoNotDisturb" to listOf("{}", "{on: 'yes'}", "{on: 5}"),
        "display.setBrightness" to listOf("{}", "{percent: 'bright'}", "{percent: -1}", "{percent: true}"),
        "display.setTimeout" to listOf("{}", "{seconds: 'long'}", "{seconds: 0}"),
        "device.setTorch" to listOf("{}", "{on: 'yes'}", "{on: 5}"),
        "clipboard.copy" to listOf("{}"),
        "apps.openUrl" to listOf("{}", "{url: 5}"),
        "apps.open" to listOf("{}", "{name: 5}"),
        "widget.set" to listOf("{}"),
        "routine.run" to listOf("{}", "{routine: 5}", "{routine: []}")
    )

    private val all = cases.flatMap { (method, args) -> args.map { method to it } }

    @Test
    fun everyMethodIsListed() {
        assertEquals(BRIDGE_METHODS, cases.keys)
        assertEquals(BRIDGE_METHODS, SCRIPT_FUNCTIONS.map { it.name }.toSet())
    }

    @Test
    fun aBadCallIsAnErrorTheScriptCanCatch() {
        val reached = mutableListOf<String>()
        val lines = runBridgeScript(
            all.joinToString("\n") { (method, args) ->
                "try { await __call('$method', $args); console.log('no error') } " +
                    "catch (e) { console.log(typeof e.message) }"
            },
            reached = reached
        )
        assertEquals(emptyList<JsBridge.OutputLine>(), lines.filter { it.isError })
        assertEquals(List(all.size) { "string" }, lines.map { it.text }.filterNot { it.startsWith("Warning: ") })
        assertEquals(emptyList<String>(), reached)
    }

    @Test
    fun aBadCallNobodyWaitsForFailsTheRunAndTheScriptGoesOn() {
        val reached = mutableListOf<String>()
        val lines = runBridgeScript(
            all.joinToString("\n") { (method, args) -> "__call('$method', $args);" } + "\nconsole.log('done');",
            reached = reached
        )
        assertEquals(all.size, lines.count { it.isError })
        assertEquals(listOf("done"), lines.filterNot { it.isError }.map { it.text })
        assertEquals(emptyList<String>(), reached)
    }

    @Test
    fun anUnknownMethodFailsTheRun() {
        val lines = runBridgeScript("__call('nope', {}); console.log('done');")
        assertEquals(
            setOf(JsBridge.OutputLine("Unknown method: nope", true), JsBridge.OutputLine("done", false)),
            lines.toSet()
        )
    }

    @Test
    fun anExtraArgumentIsRefused() {
        val refused = "Unknown argument: \"extra\""
        val reached = mutableListOf<String>()
        val lines = runBridgeScript("__call('notify.toast', {text: 'm', extra: 1});", reached = reached)
        assertEquals(listOf(JsBridge.OutputLine(refused, true)), lines)
        assertEquals(emptyList<String>(), reached)
    }

    @Test
    fun aBadEnvelopeIsRecorded() {
        val messages = listOf(
            "[]", "null", "{method: 'notify.toast', args: {}}", "{id: -1, args: {}}",
            "{id: -1, method: 'notify.toast'}", "{id: -1, method: 'notify.toast', args: 'hi'}",
            "{id: 'one', method: 'notify.toast', args: {}}"
        )
        val lines = runBridgeScript(
            messages.joinToString("\n") { "__port.postMessage(JSON.stringify($it));" }
        )
        assertEquals(List(messages.size) { true }, lines.map { it.isError })
    }
}
