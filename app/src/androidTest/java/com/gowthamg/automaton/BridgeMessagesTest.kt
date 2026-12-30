package com.gowthamg.automaton

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Messages a script can post itself, with arguments missing or of the wrong type. The script isn't
 * restricted, so nothing here may be something that would be carried out.
 */
@RunWith(AndroidJUnit4::class)
class BridgeMessagesTest {

    /** Methods that answer. */
    private val calls = mapOf(
        "fetch" to listOf("{}", "{url: 5}", "{url: []}"),
        "getDeviceInfo" to emptyList(),  // takes no arguments
        "sleep" to listOf("{}", "{ms: 'soon'}", "{ms: []}"),
        "speak" to listOf("{}"),
        "setWallpaper" to listOf("{}", "{url: 'u'}", "{screen: 'both'}", "{url: 'u', screen: 'top'}"),
        "ask" to listOf(
            "{}", "{buttons: ['a'], text: ''}", "{question: 'q', text: ''}",
            "{question: 'q', buttons: 'a', text: ''}", "{question: 'q', buttons: [], text: ''}",
            "{question: 'q', buttons: ['a']}"
        ),
        "askText" to listOf("{}", "{question: 'q'}", "{text: ''}"),
        "getNowPlaying" to emptyList(),  // takes no arguments
        "storageGet" to listOf("{}"),
        "storageSet" to listOf("{}", "{key: 'k'}", "{value: 'v'}")
    )

    /** Methods that return nothing. */
    private val commands = mapOf(
        "toast" to listOf("{}"),
        "notify" to listOf("{}", "{title: 't'}", "{body: 'b'}"),
        "vibrate" to listOf("{}", "{ms: 'long'}", "{ms: []}"),
        "alarm" to listOf("{}", "{title: 't'}", "{body: 'b'}"),
        "mediaControl" to listOf("{}", "{action: 5}", "{action: 'rewind'}"),
        "setVolume" to listOf("{}", "{percent: 50}", "{percent: 'loud', stream: 'media'}", "{percent: -1, stream: 5}"),
        "setSoundMode" to listOf("{}", "{mode: 5}"),
        "setDoNotDisturb" to listOf("{}", "{on: 'yes'}", "{on: 5}"),
        "setBrightness" to listOf("{}", "{value: 'bright'}", "{value: -1}", "{value: true}"),
        "setScreenTimeout" to listOf("{}", "{seconds: 'long'}", "{seconds: 0}"),
        "torch" to listOf("{}", "{on: 'yes'}", "{on: 5}"),
        "copyText" to listOf("{}"),
        "openUrl" to listOf("{}", "{url: 5}"),
        "openApp" to listOf("{}", "{app: 5}"),
        "showOnWidget" to listOf("{}"),
        "runRoutine" to listOf("{}", "{routine: 5}", "{routine: []}")
    )

    /** Their failure fails the run even if the script doesn't look at the result. */
    private val failsRun = setOf("speak", "ask", "askText", "storageSet", "setWallpaper")

    @Test
    fun everyMethodIsListed() {
        assertEquals(BRIDGE_METHODS, calls.keys + commands.keys)
    }

    @Test
    fun aBadCallAnswersWithAnError() {
        val cases = calls.flatMap { (method, args) -> args.map { method to it } }
        val reached = mutableListOf<String>()
        val lines = runBridgeScript(
            cases.joinToString("\n") { (method, args) ->
                "console.log(typeof (await __call('$method', $args)).error);"
            },
            reached = reached
        )
        assertEquals(List(cases.size) { "string" }, lines.filterNot { it.isError }.map { it.text })
        assertEquals(cases.count { it.first in failsRun }, lines.count { it.isError })
        assertEquals(emptyList<String>(), reached)
    }

    @Test
    fun aBadCommandFailsTheRunAndTheScriptGoesOn() {
        commands.forEach { (method, cases) ->
            cases.forEach { args ->
                val reached = mutableListOf<String>()
                val lines = runBridgeScript("__send('$method', $args); console.log('done');", reached = reached)
                val case = "$method $args: $lines"
                assertEquals(case, 1, lines.count { it.isError })
                assertEquals(case, listOf("done"), lines.filterNot { it.isError }.map { it.text })
                assertEquals(case, emptyList<String>(), reached)
            }
        }
    }

    @Test
    fun anUnknownCommandFailsTheRun() {
        val lines = runBridgeScript("__send('nope', {}); console.log('done');")
        assertEquals(
            listOf(JsBridge.OutputLine("Unknown method: nope", true), JsBridge.OutputLine("done", false)),
            lines
        )
    }

    @Test
    fun anExtraArgumentIsRefused() {
        val refused = "Unknown argument: \"extra\""
        val reached = mutableListOf<String>()
        val lines = runBridgeScript(
            "__send('toast', {msg: 'm', extra: 1}); " +
                "console.log((await __call('storageGet', {key: 'k', extra: 1})).error);",
            reached = reached
        )
        assertEquals(listOf(JsBridge.OutputLine(refused, true), JsBridge.OutputLine(refused, false)), lines)
        assertEquals(emptyList<String>(), reached)
    }

    @Test
    fun aBadEnvelopeIsRecorded() {
        val messages = listOf(
            "[]", "null", "{method: 'toast', args: {}}", "{id: -1, args: {}}", "{id: -1, method: 'toast'}",
            "{id: -1, method: 'toast', args: 'hi'}", "{id: 'one', method: 'toast', args: {}}"
        )
        val lines = runBridgeScript(
            messages.joinToString("\n") { "__port.postMessage(JSON.stringify($it));" }
        )
        assertEquals(List(messages.size) { true }, lines.map { it.isError })
    }
}
