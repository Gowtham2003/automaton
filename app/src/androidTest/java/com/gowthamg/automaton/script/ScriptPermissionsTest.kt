package com.gowthamg.automaton.script

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions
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

    private fun gated(name: String, arguments: String, permission: String, without: Permissions) =
        name to Gated("atm.$name($arguments)", needs(name, permission), without)

    private val gated = mapOf(
        "http.request" to Gated(
            "atm.http.request('https://example.invalid')",
            "http.request() to example.invalid needs \"example.invalid\" in the \"network\" permission",
            all.copy(network = emptySet())
        ),
        gated("device.info", "", "deviceInfo", without(Permission.DEVICE_INFO)),
        gated("sound.getVolume", "", "deviceInfo", without(Permission.DEVICE_INFO)),
        gated("sound.getMode", "", "deviceInfo", without(Permission.DEVICE_INFO)),
        gated("sound.getDoNotDisturb", "", "deviceInfo", without(Permission.DEVICE_INFO)),
        gated("display.getBrightness", "", "deviceInfo", without(Permission.DEVICE_INFO)),
        gated("display.getTimeout", "", "deviceInfo", without(Permission.DEVICE_INFO)),
        gated("calendar.events", "{hours: 0}", "readCalendar", without(Permission.CALENDAR)),
        gated("calendar.add", "''", "addCalendarEvents", without(Permission.CALENDAR_ADD)),
        gated("network.wifiName", "", "wifiName", without(Permission.WIFI_NAME)),
        gated("media.nowPlaying", "", "nowPlaying", without(Permission.NOW_PLAYING)),
        gated("display.setWallpaper", "'https://example.invalid/a.jpg'", "wallpaper", noWallpaper),
        gated("media.play", "", "sound", noSound),
        gated("media.pause", "", "sound", noSound),
        gated("media.next", "", "sound", noSound),
        gated("media.previous", "", "sound", noSound),
        gated("speech.say", "''", "sound", noSound),
        gated("ask.choice", "'q'", "notify", noNotify),
        gated("ask.text", "'q'", "notify", noNotify),
        gated("notify.show", "'t'", "notify", noNotify),
        gated("notify.remove", "'i'", "notify", noNotify),
        gated("alarm.ring", "'t'", "sound", noSound),
        gated("sound.setVolume", "-1", "sound", noSound),
        gated("sound.setMode", "'none'", "sound", noSound),
        gated("sound.setDoNotDisturb", "false", "sound", noSound),
        gated("display.setBrightness", "-1", "display", noDisplay),
        gated("display.setTimeout", "-1", "display", noDisplay),
        gated("clipboard.copy", "'x'", "clipboard", without(Permission.CLIPBOARD)),
        gated("apps.openUrl", "'file:///none'", "open", noOpen),
        gated("apps.open", "'no such app'", "open", noOpen),
        "routine.run" to Gated("atm.routine.run('no such routine')", "routine.run() isn't allowed in plugins", all)
    )

    /** What any script may use: it stays on the phone and is easy to notice or undo. */
    private val free = setOf(
        "time.sleep", "notify.toast", "device.vibrate", "device.setTorch", "widget.set", "storage.get", "storage.set", "storage.delete",
        "storage.keys", "base64.encode", "base64.decode", "crypto.hash", "crypto.hmac", "crypto.randomBytes",
        "crypto.randomUUID"
    )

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
                listOf("${case.call};", "await ${case.call};").forEach { script ->
                    val lines = runBridgeScript(script, permissions, reached)
                    assertEquals(script, listOf(JsBridge.OutputLine(case.error, true)), lines)
                    assertEquals(script, emptyList<String>(), reached)
                }
            }
        }
    }
}
