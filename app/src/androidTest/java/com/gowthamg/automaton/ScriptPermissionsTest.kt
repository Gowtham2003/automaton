package com.gowthamg.automaton

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** That what a script may not use is refused, in the real sandbox. */
@RunWith(AndroidJUnit4::class)
class ScriptPermissionsTest {

    /** [call] does no harm even if it isn't refused. [without] is every permission but the one it needs. */
    private class Gated(val call: String, val error: String, val without: Permissions)

    private val all = Permissions(
        network = setOf(Permissions.ANY_HOST, "http://*"), granted = Permission.entries.toSet()
    )

    private fun needs(function: String, permission: String) = "$function() needs the \"$permission\" permission"

    private fun without(permission: Permission) = all.copy(granted = all.granted - permission)

    private val noNotify = without(Permission.NOTIFY)
    private val noSound = without(Permission.SOUND)
    private val noOpen = without(Permission.OPEN)
    private val noDisplay = without(Permission.DISPLAY)
    private val noWallpaper = without(Permission.WALLPAPER)

    private val gated = mapOf(
        "fetch" to Gated(
            "await fetch('https://example.invalid')",
            "fetch() to example.invalid needs \"example.invalid\" in the \"network\" permission",
            all.copy(network = emptySet())
        ),
        "getDeviceInfo" to Gated("await getDeviceInfo()", needs("getDeviceInfo", "deviceInfo"), without(Permission.DEVICE_INFO)),
        "getNowPlaying" to Gated(
            "await getNowPlaying()", needs("getNowPlaying", "nowPlaying"), without(Permission.NOW_PLAYING)
        ),
        "setWallpaper" to Gated(
            "await setWallpaper('https://example.invalid/a.jpg')", needs("setWallpaper", "wallpaper"), noWallpaper
        ),
        "mediaControl" to Gated("mediaControl('none')", needs("mediaControl", "sound"), noSound),
        "speak" to Gated("await speak('')", needs("speak", "sound"), noSound),
        "ask" to Gated("await ask('q')", needs("ask", "notify"), noNotify),
        "askText" to Gated("await askText('q')", needs("askText", "notify"), noNotify),
        "notify" to Gated("notify('t', 'b')", needs("notify", "notify"), noNotify),
        "alarm" to Gated("alarm()", needs("alarm", "sound"), noSound),
        "setVolume" to Gated("setVolume(-1)", needs("setVolume", "sound"), noSound),
        "setSoundMode" to Gated("setSoundMode('none')", needs("setSoundMode", "sound"), noSound),
        "setDoNotDisturb" to Gated("setDoNotDisturb(false)", needs("setDoNotDisturb", "sound"), noSound),
        "setBrightness" to Gated("setBrightness(-1)", needs("setBrightness", "display"), noDisplay),
        "setScreenTimeout" to Gated("setScreenTimeout(-1)", needs("setScreenTimeout", "display"), noDisplay),
        "copyText" to Gated("copyText('x')", needs("copyText", "clipboard"), without(Permission.CLIPBOARD)),
        "openUrl" to Gated("openUrl('file:///none')", needs("openUrl", "open"), noOpen),
        "openApp" to Gated("openApp('no such app')", needs("openApp", "open"), noOpen),
        "runRoutine" to Gated("runRoutine('no such routine')", "runRoutine() isn't allowed in plugins", all)
    )

    /** What any script may use: it stays on the phone and is easy to notice or undo. */
    private val free = setOf("sleep", "toast", "vibrate", "torch", "showOnWidget", "storageGet", "storageSet")

    @Test
    fun everyFunctionIsListed() {
        // A new function goes in one of the two, and needs a gate in Functions.kt if it reaches outside the sandbox
        assertEquals(BRIDGE_METHODS, gated.keys + free)
    }

    @Test
    fun eachIsRefusedWithoutItsPermission() {
        gated.forEach { (name, case) ->
            listOf(Permissions(), case.without).forEach { permissions ->
                val reached = mutableListOf<String>()
                val lines = runBridgeScript("${case.call};", permissions, reached)
                assertEquals(name, listOf(JsBridge.OutputLine(case.error, true)), lines)
                assertEquals(name, emptyList<String>(), reached)
            }
        }
    }

    @Test
    fun postingTheMessageTheOtherWayDoesNotGetAround() {
        val reached = mutableListOf<String>()
        val lines = runBridgeScript(
            """
            __send('ask', { question: 'q', buttons: ['a'], text: '' });
            console.log((await __call('alarm', { title: 't', body: 'b' })).error);
            """,
            Permissions(), reached
        )
        val alarm = "alarm() was sent the wrong way"
        assertEquals(
            listOf(
                JsBridge.OutputLine("ask() was sent the wrong way", true),
                JsBridge.OutputLine(alarm, true),
                JsBridge.OutputLine(alarm, false)
            ),
            lines
        )
        assertEquals(emptyList<String>(), reached)
    }
}
