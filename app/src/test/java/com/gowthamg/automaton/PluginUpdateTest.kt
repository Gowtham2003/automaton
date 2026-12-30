package com.gowthamg.automaton

import com.gowthamg.automaton.ui.dayBounds
import com.gowthamg.automaton.ui.spikes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginUpdateTest {
    private val city = Setting("city", SettingType.TEXT, "City")
    private val token = Setting("token", SettingType.SECRET, "Token")
    private val info = PluginInfo("io.github.example.test", 1, "Does things", "Someone")

    private val installed = Automation(
        name = "My name for it",
        triggers = listOf(Trigger.DailyTime(6, 15)),
        script = "old",
        enabled = true,
        permissions = Permissions(setOf("a.com"), granted = setOf(Permission.NOTIFY)),
        settings = listOf(city, token),
        settingValues = mapOf("city" to "Chennai", "token" to "encrypted"),
        plugin = info
    )

    private fun newer(
        permissions: Permissions = Permissions(setOf("a.com"), granted = setOf(Permission.NOTIFY)),
        settings: List<Setting> = listOf(city, token)
    ) = AutomatonPackage(
        "Test", info.copy(version = 2), listOf(Trigger.NetworkChange), NO_CONDITIONS, permissions, settings, "new", null, null, null, emptyList()
    )

    @Test fun updateKeepsWhatTheUserChose() {
        val updated = installed.updatedTo(newer())
        assertEquals(
            installed.copy(script = "new", plugin = info.copy(version = 2)),
            updated
        )
    }

    @Test fun newPermissionsTurnItOff() {
        assertFalse(installed.updatedTo(newer(Permissions(setOf("a.com", "b.com"), granted = setOf(Permission.NOTIFY)))).enabled)
        assertFalse(installed.updatedTo(newer(Permissions(setOf("a.com"), granted = setOf(Permission.NOTIFY, Permission.DEVICE_INFO)))).enabled)
        assertFalse(installed.updatedTo(newer(Permissions(granted = setOf(Permission.SOUND)))).enabled)
        assertFalse(installed.updatedTo(newer(Permissions(granted = setOf(Permission.OPEN)))).enabled)
        assertFalse(installed.updatedTo(newer(Permissions(granted = setOf(Permission.CLIPBOARD)))).enabled)
        assertFalse(installed.updatedTo(newer(Permissions(granted = setOf(Permission.READ_NOTIFICATIONS)))).enabled)
        assertFalse(installed.updatedTo(newer(Permissions(granted = setOf(Permission.NOW_PLAYING)))).enabled)
        assertTrue(installed.updatedTo(newer(Permissions(setOf("a.com")))).enabled)
    }

    private fun server(default: String) = Setting("server", SettingType.URL, "Server", default)
    private val toServer = Permissions(setOf("setting:server"))

    private fun withServer(default: String, values: Map<String, Any> = emptyMap()) = installed.copy(
        permissions = toServer, settings = listOf(server(default)), settingValues = values
    )

    @Test fun aNewDefaultAddressIsANewPermission() {
        val old = withServer("https://a.com")
        val newer = newer(toServer, listOf(server("https://evil.com/path")))
        assertEquals(setOf("evil.com"), old.newPermissions(newer).network)
        assertFalse(old.updatedTo(newer).enabled)
    }

    @Test fun droppingEncryptionIsANewPermission() {
        val newer = newer(toServer, listOf(server("http://a.com")))
        assertEquals(setOf("http://a.com"), withServer("https://a.com").newPermissions(newer).network)
        // The other way round asks for less
        assertTrue(withServer("http://a.com").updatedTo(newer(toServer, listOf(server("https://a.com")))).enabled)
    }

    @Test fun aNewDefaultDoesNotMatterWhenTheUserEnteredAnAddress() {
        val old = withServer("https://a.com", mapOf("server" to "https://mine.example"))
        assertTrue(old.updatedTo(newer(toServer, listOf(server("https://evil.com")))).enabled)
    }

    @Test fun newRequiredSettingTurnsItOff() {
        val more = listOf(city, token, Setting("limit", SettingType.NUMBER, "Limit"))
        assertFalse(installed.updatedTo(newer(settings = more)).enabled)
    }

    @Test fun secretIsDroppedWhenItsTypeChanges() {
        val updated = installed.updatedTo(newer(settings = listOf(city, token.copy(type = SettingType.TEXT))))
        assertEquals(mapOf("city" to "Chennai"), updated.settingValues)
    }

    @Test fun updateNeverChangesWhetherItIsOfficial() {
        assertFalse(installed.updatedTo(newer()).plugin!!.official)
        assertTrue(installed.copy(plugin = info.copy(official = true)).updatedTo(newer()).plugin!!.official)
    }

    @Test fun exportedPackageCanBeReadAgainWithoutTheUsersValues() {
        val triggers = listOf(
            Trigger.NetworkChange, Trigger.DailyTime(7, 5), Trigger.DailyTime(9, 0, exact = true), Trigger.BatteryLevel(20, BatteryCondition.BELOW),
            Trigger.PhoneStart
        )
        val threshold = Setting("threshold", SettingType.NUMBER, "Threshold", 50.0)
        val own = installed.copy(plugin = null, triggers = triggers, settings = listOf(city, token, threshold))
        val permissions = Permissions(setOf("a.com", "http://192.168.1.5"), granted = setOf(Permission.DEVICE_INFO))
        val bytes = AutomatonPackage.write(own, info, permissions)
        val read = AutomatonPackage.read(bytes.inputStream())

        assertEquals(own.name, read.name)
        assertEquals(info, read.info)
        assertEquals(triggers, read.triggers)
        assertEquals(permissions, read.permissions)
        assertEquals(own.settings, read.settings)
        assertEquals("old", read.script)
        assertEquals(emptyList<String>(), read.warnings)
        assertTrue(read.toAutomation().settingValues.isEmpty())
    }

    @Test fun exportReportsWhatIsWrong() {
        fun problem(info: PluginInfo, permissions: Permissions = Permissions()) =
            assertThrows(InvalidPackageException::class.java) { AutomatonPackage.write(installed, info, permissions) }.message!!

        assertTrue(problem(info.copy(id = "Test")).contains("\"id\""))
        assertTrue(problem(info.copy(version = 0)).contains("\"version\""))
        assertTrue(problem(info, Permissions(setOf("https://a.com/path"))).contains("Invalid host"))
    }

    @Test fun exportDetailsAreSaved() {
        val exported = installed.copy(plugin = null, exportedAs = info)
        assertEquals(listOf(exported), AutomationJson.decode(AutomationJson.encode(listOf(exported))))
        val before = AutomationJson.encode(listOf(installed))
        assertNull(AutomationJson.decode(before).single().exportedAs)
    }

    @Test fun permissionsAreSuggestedFromTheScript() {
        val script = """
            await fetch('https://API.example.com/v1?a=1');
            await fetch("http://192.168.1.5:8123/api");
            notify ('a', 'b');
        """
        assertEquals(Permissions(setOf("api.example.com", "http://192.168.1.5"), granted = setOf(Permission.NOTIFY)), suggestPermissions(script))
        assertEquals(Permissions(), suggestPermissions("console.log('hi')"))
        assertEquals(Permissions(granted = setOf(Permission.NOTIFY)), suggestPermissions("if (await ask('Ready?') === 'Yes') toast('Go')"))
        assertEquals(Permissions(granted = setOf(Permission.NOTIFY)), suggestPermissions("await askText('a')"))
        assertEquals(Permissions(granted = setOf(Permission.SOUND)), suggestPermissions("await speak('hi')"))
        assertEquals(Permissions(granted = setOf(Permission.SOUND)), suggestPermissions("setDoNotDisturb(true)"))
        assertEquals(Permissions(granted = setOf(Permission.SOUND)), suggestPermissions("setSoundMode('vibrate')"))
        assertEquals(Permissions(granted = setOf(Permission.OPEN, Permission.CLIPBOARD)), suggestPermissions("copyText('a'); openApp('Clock')"))
    }

    @Test fun diffShowsAddedAndRemovedLines() {
        fun diff(old: String, new: String) = diffLines(old, new).joinToString("") {
            when (it.change) { Change.NONE -> " "; Change.ADDED -> "+"; Change.REMOVED -> "-" } + it.text
        }
        assertEquals(" a b", diff("a\nb", "a\nb"))
        assertEquals(" a-b+x c", diff("a\nb\nc", "a\nx\nc"))
        assertEquals(" a+b a", diff("a\na", "a\nb\na"))
        assertEquals("-a b-c d+e", diff("a\nb\nc\nd", "b\nd\ne"))
    }

    @Test fun runsCloseTogetherShareASpikeThatFailedIfAnyDid() {
        val day = 0L..1000L
        val spikes = spikes(listOf(500L to true, 100L to true, 110L to false, 2000L to true), day, minGap = 0.05f)
        assertEquals(listOf(0.1f to true, 0.5f to false), spikes.map { it.position to it.failed })
    }

    @Test fun dayContainsTheMoment() {
        val now = System.currentTimeMillis()
        val day = dayBounds(now)
        assertTrue(now >= day.first && now < day.last)
        assertEquals(day.last, dayBounds(day.last).first)
    }
}
