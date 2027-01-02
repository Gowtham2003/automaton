package com.gowthamg.automaton.plugin

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.BatteryCondition
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PluginInfo
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.SunEvent
import com.gowthamg.automaton.model.TRIGGER_TYPES
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.effectiveSettings
import com.gowthamg.automaton.store.AutomationJson
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AutomatonPackageTest {

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun manifest(change: JSONObject.() -> Unit = {}) = JSONObject(
        """
        {
          "format": 1, "id": "io.github.example.rain-alert", "name": "Rain alert", "version": 2,
          "triggers": [
            {"type": "dailyTime", "hour": 7, "minute": 30},
            {"type": "battery", "condition": "below", "threshold": 20},
            {"type": "network"}
          ],
          "permissions": {"network": ["api.example.com", "setting:server"], "notify": true},
          "settings": [
            {"key": "server", "type": "url", "label": "Server"},
            {"key": "threshold", "type": "number", "label": "Threshold", "default": 50},
            {"key": "units", "type": "choice", "label": "Units", "options": ["C", "F"], "default": "C"},
            {"key": "token", "type": "secret", "label": "Token"},
            {"key": "quiet", "type": "boolean", "label": "Quiet"}
          ]
        }
        """
    ).apply(change).toString().toByteArray()

    private fun read(bytes: ByteArray) = AutomatonPackage.read(bytes.inputStream())

    private fun errorOf(bytes: ByteArray): String =
        assertThrows(InvalidPackageException::class.java) { read(bytes) }.message.orEmpty()

    private fun errorOf(change: JSONObject.() -> Unit) =
        errorOf(zip("manifest.json" to manifest(change), "main.js" to byteArrayOf()))

    private fun assertMentions(expected: String, message: String) = assertTrue(message, expected in message)

    @Test
    fun `a complete package is read and survives being saved`() {
        val icon = byteArrayOf(1, 2, 3)
        val pkg = read(
            zip(
                "manifest.json" to manifest { put("author", "Someone").put("future", 1) },
                "main.js" to "toast('héllo')".toByteArray(),
                "README.md" to "# Hi".toByteArray(),
                "icon.png" to icon,
                "src/other.js" to byteArrayOf()
            )
        )
        assertEquals("toast('héllo')", pkg.script)
        assertEquals("# Hi", pkg.readme)
        assertArrayEquals(icon, pkg.icon)
        assertEquals(listOf("Unknown manifest field: future", "Unused file: src/other.js"), pkg.warnings)

        val automation = pkg.toAutomation()
        assertEquals(false, automation.enabled)
        assertEquals(PluginInfo("io.github.example.rain-alert", 2, author = "Someone"), automation.plugin)
        assertEquals(
            listOf(Trigger.DailyTime(7, 30), Trigger.BatteryLevel(20, BatteryCondition.BELOW), Trigger.NetworkChange),
            automation.triggers
        )
        assertEquals(listOf(null, 50.0, "C", null, false), automation.settings.map { it.default })

        val filledIn = automation.copy(settingValues = mapOf("threshold" to 12.5, "quiet" to true, "units" to "F"))
        assertEquals(listOf(filledIn), AutomationJson.decode(AutomationJson.encode(listOf(filledIn))))
    }

    @Test
    fun `an undeclared permission is not granted and official can't be claimed`() {
        val pkg = read(zip("manifest.json" to manifest {
            remove("permissions")
            put("official", true)
        }, "main.js" to byteArrayOf()))
        assertEquals(Permissions(), pkg.toAutomation().permissions)
        assertEquals(false, pkg.toAutomation().plugin?.official)
    }

    @Test
    fun `a saved plugin without permissions is dropped`() {
        val saved = JSONArray(AutomationJson.encode(listOf(
            read(zip("manifest.json" to manifest(), "main.js" to byteArrayOf())).toAutomation()
        )))
        saved.getJSONObject(0).remove("permissions")
        assertEquals(emptyList<Automation>(), AutomationJson.decode(saved.toString()))
    }

    @Test
    fun `a package can ask for this version of the script API, but not a newer one`() {
        val asks = read(zip("manifest.json" to manifest { put("minApi", 1) }, "main.js" to byteArrayOf()))
        val plain = read(zip("manifest.json" to manifest(), "main.js" to byteArrayOf()))
        assertEquals(emptyList<String>(), asks.warnings)
        assertEquals(emptyList<String>(), plain.warnings)
        assertEquals("This package needs a newer version of Automaton", errorOf { put("minApi", 2) })
    }

    @Test
    fun `broken archives are refused`() {
        assertMentions("no manifest.json", errorOf("not a zip".toByteArray()))
        assertMentions("not in a folder", errorOf(zip("rain/manifest.json" to manifest())))
        assertMentions("main.js is missing", errorOf(zip("manifest.json" to manifest())))
        assertMentions("UTF-8", errorOf(zip("manifest.json" to manifest(), "main.js" to byteArrayOf(-1))))
        val good = zip("manifest.json" to manifest(), "main.js" to ByteArray(5000) { (it * 31 % 97).toByte() })
        assertMentions("damaged", errorOf(good.copyOf(good.size / 2)))
    }

    @Test
    fun `oversized packages are refused, including ones that only unpack large`() {
        val bomb = zip("manifest.json" to manifest(), "main.js" to ByteArray(50 * 1024 * 1024))
        assertTrue(bomb.size < AutomatonPackage.MAX_BYTES)
        assertMentions("larger than 1 MB", errorOf(bomb))
        val half = ByteArray(AutomatonPackage.MAX_BYTES * 2 / 3)
        assertMentions("when unpacked", errorOf(zip("manifest.json" to manifest(), "main.js" to half, "b" to half)))
        assertMentions("larger than 1 MB", errorOf(ByteArray(AutomatonPackage.MAX_BYTES + 1)))
    }

    @Test
    fun `a repeated file is refused`() {
        // ZipOutputStream won't write duplicates, so rename an entry in the finished archive
        val bytes = zip("manifest.json" to manifest(), "main.js" to byteArrayOf(), "mainXjs" to "evil()".toByteArray())
        val text = String(bytes, Charsets.ISO_8859_1).replace("mainXjs", "main.js")
        assertMentions("main.js twice", errorOf(text.toByteArray(Charsets.ISO_8859_1)))
    }

    @Test
    fun `bad manifests are refused with the reason`() {
        assertMentions("format 2", errorOf { put("format", 2) })
        assertMentions("\"id\"", errorOf { put("id", "Rain") })
        assertMentions("\"name\"", errorOf { put("name", "Rain\nalert") })
        assertMentions("\"name\" must be text", errorOf { put("name", 3) })
        assertMentions("\"summary\"", errorOf { put("summary", "x".repeat(41)) })
        assertMentions("\"summary\"", errorOf { put("summary", "Rain\nalert") })
        assertMentions("\"version\"", errorOf { put("version", 0) })
        assertMentions("whole number", errorOf { put("version", "2") })
        assertMentions("homepage", errorOf { put("homepage", "javascript:alert(1)") })
        assertMentions("\"main\"", errorOf { put("main", "../main.js") })
        assertMentions("At least one trigger", errorOf { put("triggers", JSONArray()) })
        assertMentions("teleport", errorOf { put("triggers", JSONArray("""[{"type":"teleport"}]""")) })
        assertMentions("out of range", errorOf { put("triggers", JSONArray("""[{"type":"dailyTime","hour":24,"minute":0}]""")) })
        assertMentions("contacts", errorOf { put("permissions", JSONObject("""{"contacts":true}""")) })
        val deep = "[".repeat(200_000).toByteArray()
        assertMentions("Invalid manifest.json", errorOf(zip("manifest.json" to deep, "main.js" to byteArrayOf())))
    }

    @Test
    fun `a summary survives being exported and saved`() {
        val info = PluginInfo("a.b", 1, summary = "x".repeat(40))
        val rain = Automation(name = "Rain", triggers = listOf(Trigger.Manual), script = "", exportedAs = info)
        assertEquals(info, read(AutomatonPackage.write(rain, info, Permissions())).info)
        assertEquals(listOf(rain), AutomationJson.decode(AutomationJson.encode(listOf(rain))))
    }

    @Test
    fun `every trigger type survives being exported`() {
        val triggers = TRIGGER_TYPES + Trigger.Charger(connected = false) + Trigger.DailyTime(6, 45, exact = true) +
            Trigger.Screen(ScreenState.OFF) + Trigger.Screen(ScreenState.UNLOCKED)
        val exported = AutomatonPackage.write(
            Automation(name = "All", triggers = triggers, script = ""), PluginInfo("a.b", 1),
            Permissions(granted = setOf(Permission.READ_NOTIFICATIONS, Permission.SMS, Permission.CALENDAR))
        )
        assertEquals(triggers, read(exported).triggers)
    }

    @Test
    fun `the location of a sun trigger is never exported`() {
        val dusk = Automation(name = "Dusk", triggers = listOf(Trigger.Sun(SunEvent.SUNSET, -30, 51.51, -0.13)), script = "")

        val exported = AutomatonPackage.write(dusk, PluginInfo("a.b", 1), Permissions())

        assertEquals(listOf(Trigger.Sun(SunEvent.SUNSET, -30, null, null)), read(exported).triggers)
    }

    @Test
    fun `a Bluetooth device is saved but never exported`() {
        val car = Automation(name = "Car", triggers = listOf(Trigger.Bluetooth("AA:BB", "My car", false)), script = "")
        assertEquals(listOf(car), AutomationJson.decode(AutomationJson.encode(listOf(car))))
        val exported = AutomatonPackage.write(car, PluginInfo("a.b", 1), Permissions())
        assertEquals(listOf(Trigger.Bluetooth("", "", false)), read(exported).triggers)
    }

    @Test
    fun `an NFC tag is saved but never exported`() {
        val desk = Automation(name = "Desk", triggers = listOf(Trigger.Nfc("04A1", "Desk")), script = "")
        assertEquals(listOf(desk), AutomationJson.decode(AutomationJson.encode(listOf(desk))))
        val exported = AutomatonPackage.write(desk, PluginInfo("a.b", 1), Permissions())
        assertEquals(listOf(Trigger.Nfc("", "")), read(exported).triggers)
    }

    @Test
    fun `an export names the app whose notifications it needs, but not the words`() {
        val rent = Automation(name = "Rent", triggers = listOf(Trigger.AppNotification("com.bank", "Priya")), script = "")
        assertEquals(listOf(rent), AutomationJson.decode(AutomationJson.encode(listOf(rent))))
        val exported = AutomatonPackage.write(rent, PluginInfo("a.b", 1), Permissions(granted = setOf(Permission.READ_NOTIFICATIONS)))
        assertEquals(listOf(Trigger.AppNotification("com.bank", "")), read(exported).triggers)
    }

    @Test
    fun `a text trigger keeps any and drops what names people`() {
        val rent = Automation(
            name = "Rent", script = "",
            triggers = listOf(Trigger.TextMessage(from = "Priya", words = "rent"), Trigger.TextMessage(any = true))
        )
        assertEquals(listOf(rent), AutomationJson.decode(AutomationJson.encode(listOf(rent))))
        val exported = AutomatonPackage.write(rent, PluginInfo("a.b", 1), Permissions(granted = setOf(Permission.SMS)))
        assertEquals(listOf(Trigger.TextMessage(), Trigger.TextMessage(any = true)), read(exported).triggers)
    }

    @Test
    fun `a text trigger needs its permission`() {
        assertMentions("readSms", errorOf { put("triggers", JSONArray("""[{"type":"sms","any":true}]""")) })
    }

    @Test
    fun `a notification trigger needs its permission`() {
        assertMentions("readNotifications", errorOf { put("triggers", JSONArray("""[{"type":"notification"}]""")) })
    }

    @Test
    fun `a package can name a Wi-Fi network but an export never does`() {
        val eduroam = Trigger.Wifi("eduroam", connected = true)
        val named = zip("manifest.json" to manifest {
            put("triggers", JSONArray("""[{"type":"wifi","ssid":"eduroam","connected":true}]"""))
        }, "main.js" to byteArrayOf())
        assertEquals(listOf(eduroam), read(named).triggers)

        val home = Automation(name = "Home", triggers = listOf(Trigger.Wifi("My street 5", true)), script = "")
        assertEquals(listOf(home), AutomationJson.decode(AutomationJson.encode(listOf(home))))
        val exported = AutomatonPackage.write(home, PluginInfo("a.b", 1), Permissions())
        assertEquals(listOf(Trigger.Wifi("", true)), read(exported).triggers)

        assertMentions("ssid", errorOf {
            put("triggers", JSONArray("""[{"type":"wifi","ssid":"${"x".repeat(33)}","connected":true}]"""))
        })
    }

    @Test
    fun `a charger trigger must say which change it is for`() {
        listOf("""[{"type":"charger"}]""", """[{"type":"charger","connected":"yes"}]""").forEach {
            assertMentions("\"connected\"", errorOf { put("triggers", JSONArray(it)) })
        }
    }

    @Test
    fun `a repeat must use one of the offered intervals`() {
        listOf(0, 1, 45).forEach {
            assertMentions("15, 30", errorOf { put("triggers", JSONArray("""[{"type":"interval","minutes":$it}]""")) })
        }
    }

    @Test
    fun `bad settings are refused`() {
        fun setting(json: String) = errorOf { put("settings", JSONArray("[$json]")); remove("permissions") }
        assertMentions("password", setting("""{"key":"a","type":"password","label":"A"}"""))
        assertMentions("twice", setting("""{"key":"a","type":"text","label":"A"},{"key":"a","type":"text","label":"B"}"""))
        assertMentions("options", setting("""{"key":"a","type":"choice","label":"A"}"""))
        assertMentions("Must be a number", setting("""{"key":"a","type":"number","label":"A","default":"5"}"""))
        assertMentions("Must be one of", setting("""{"key":"a","type":"choice","label":"A","options":["x"],"default":"y"}"""))
        assertMentions("can't have a default", setting("""{"key":"a","type":"secret","label":"A","default":"x"}"""))
    }

    @Test
    fun `a host setting must exist and be a url`() {
        assertMentions("nope", errorOf { put("permissions", JSONObject("""{"network":["setting:nope"]}""")) })
        assertMentions("token", errorOf { put("permissions", JSONObject("""{"network":["setting:token"]}""")) })
    }

    @Test
    fun `a host setting allows only the host the user entered`() {
        val permissions = Permissions(network = setOf("api.example.com", "setting:server"))
        assertEquals(
            setOf("api.example.com", "home.local"),
            permissions.resolve(mapOf("server" to "https://Home.local:8123/api")).network
        )
        assertEquals(
            setOf("api.example.com", "http://192.168.1.5"),
            permissions.resolve(mapOf("server" to "HTTP://192.168.1.5:8123")).network
        )
        listOf("https://*/", "http://*/", "https://*.com/", "https://a@b.test/", "ftp://b.test/", "b.test").forEach {
            assertEquals(it, setOf("api.example.com"), permissions.resolve(mapOf("server" to it)).network)
        }
        assertEquals(setOf("api.example.com"), permissions.resolve(emptyMap()).network)
    }

    @Test
    fun `scripts get saved values, then defaults, and nothing for what is missing`() {
        val automation = read(zip("manifest.json" to manifest(), "main.js" to byteArrayOf())).toAutomation()
        val defaults = mapOf<String, Any>("threshold" to 50.0, "units" to "C", "quiet" to false)
        assertEquals(defaults, automation.effectiveSettings { it })

        val saved = automation.copy(
            settingValues = mapOf("server" to "https://a.test", "units" to "gone", "token" to "x", "other" to "y")
        )
        assertEquals(
            defaults + mapOf("server" to "https://a.test", "token" to "decrypted x"),
            saved.effectiveSettings { "decrypted $it" }
        )
        assertEquals(defaults + ("server" to "https://a.test"), saved.effectiveSettings { null })
    }

    @Test
    fun `the switch and the ends are shared`() {
        val package_ = read(zip("manifest.json" to manifest {
            put("putBack", true)
            put(
                "triggers", JSONArray()
                    .put(JSONObject().put("type", "dailyTime").put("hour", 22).put("minute", 0).put("until", "07:00"))
                    .put(JSONObject().put("type", "sun").put("event", "sunset").put("untilOffset", 30))
            )
        }, "main.js" to ByteArray(0)))
        assertEquals(
            listOf(Trigger.DailyTime(22, 0, until = 420), Trigger.Sun(SunEvent.SUNSET, 0, null, null, untilOffset = 30)),
            package_.triggers
        )
        assertTrue(package_.toAutomation().putBack)
        assertEquals(emptyList<String>(), package_.warnings)
        assertEquals("07:00", AutomatonPackage.triggerJson(package_.triggers.first()).getString("until"))
    }


    private fun severalFiles(main: String, vararg others: Pair<String, String>) = read(
        zip(
            "manifest.json" to manifest(), "main.js" to main.toByteArray(),
            *others.map { (name, text) -> name to text.toByteArray() }.toTypedArray()
        )
    )

    private fun reply(script: String, vararg used: String): Linker =
        { JSONObject().put("script", script).put("used", JSONArray(used.toList())).toString() }

    @Test
    fun `a single file without imports is not linked`() = runBlocking {
        val plugin = severalFiles("console.log('important')")
        assertEquals("console.log('important')", plugin.linked { error("called") }.script)
    }

    @Test
    fun `a single file with an export is linked`() = runBlocking {
        assertEquals("x", severalFiles("export const a = 1").linked(reply("x")).script)
    }

    @Test
    fun `helper files are sent to the linker`() = runBlocking {
        var sent = JSONObject()
        severalFiles("run()", "lib/a.js" to "export const a = 1").linked { request ->
            sent = JSONObject(request)
            reply("x")(request)
        }
        assertEquals("main.js", sent.getString("main"))
        val files = sent.getJSONObject("files")
        assertEquals("run()", files.getString("main.js"))
        assertEquals("export const a = 1", files.getString("lib/a.js"))
        assertEquals(2, files.length())
    }

    @Test
    fun `the linked script replaces main`() = runBlocking {
        val linked = severalFiles("import './a.js'", "a.js" to "").linked(reply("joined", "a.js"))
        assertEquals("joined", linked.toAutomation().script)
        assertTrue(linked.modules.isEmpty())
        assertEquals(emptyList<String>(), linked.warnings)
    }

    @Test
    fun `a linker error rejects the package`() {
        val plugin = severalFiles("import './a.js'")
        val error = assertThrows(InvalidPackageException::class.java) {
            runBlocking { plugin.linked { """{"error": "main.js line 1: no"}""" } }
        }
        assertEquals("main.js line 1: no", error.message)
    }

    @Test
    fun `a reply that makes no sense rejects the package`() {
        val plugin = severalFiles("import './a.js'")
        assertThrows(InvalidPackageException::class.java) { runBlocking { plugin.linked { "undefined" } } }
    }

    @Test
    fun `unused files are warned about`() = runBlocking {
        val linked = severalFiles("import './a.js'", "a.js" to "", "b.js" to "").linked(reply("x", "a.js"))
        assertEquals(listOf("Unused file: b.js"), linked.warnings)
    }

    @Test
    fun `paths with dot segments are not modules`() {
        val plugin = severalFiles("run()", "../a.js" to "", "lib/./b.js" to "", "/c.js" to "")
        assertTrue(plugin.modules.isEmpty())
        assertEquals(3, plugin.warnings.size)
    }

    @Test
    fun `the script the manifest names is main, whatever else is there`() = runBlocking {
        val plugin = read(
            zip(
                "manifest.json" to manifest { put("main", "app.js") }, "app.js" to "import './main.js'".toByteArray(),
                "main.js" to "export const a = 1".toByteArray()
            )
        )
        var sent = JSONObject()
        plugin.linked { request ->
            sent = JSONObject(request)
            reply("x", "main.js")(request)
        }
        assertEquals("app.js", sent.getString("main"))
        assertEquals("export const a = 1", sent.getJSONObject("files").getString("main.js"))
    }

    @Test
    fun `a joined script over 1 MB is refused`() {
        val plugin = severalFiles("import './a.js'", "a.js" to "")
        val error = assertThrows(InvalidPackageException::class.java) {
            runBlocking { plugin.linked(reply("x".repeat(AutomatonPackage.MAX_BYTES + 1), "a.js")) }
        }
        assertMentions("larger than 1 MB", error.message.orEmpty())
    }

    @Test
    fun `a module can have spaces in its name`() {
        val plugin = severalFiles("run()", "lib/my file.js" to "")
        assertEquals(setOf("lib/my file.js"), plugin.modules.keys)
    }

    @Test
    fun `a script that isn't text only blocks a package that imports it`() = runBlocking {
        val plugin = read(
            zip(
                "manifest.json" to manifest(), "main.js" to "run()".toByteArray(),
                "old.js" to byteArrayOf(0xC3.toByte(), 0x28)
            )
        )
        var sent = JSONObject()
        val linked = plugin.linked { request ->
            sent = JSONObject(request)
            reply("run()")(request)
        }
        assertTrue(sent.getJSONObject("files").isNull("old.js"))
        assertTrue(sent.getJSONObject("files").has("old.js"))
        assertEquals(listOf("Unused file: old.js"), linked.warnings)
    }
}
