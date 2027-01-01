package com.gowthamg.automaton.ui.editor

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.PermissionSummary
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.TRIGGER_TYPES
import com.gowthamg.automaton.model.missingSettings
import com.gowthamg.automaton.store.AutomationJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsFormTest {

    private fun setting(type: SettingType, default: Any? = null) =
        Setting("k", type, "Label", default, options = if (type == SettingType.CHOICE) listOf("a", "b") else emptyList())

    @Test
    fun `numbers are parsed and shown without a needless fraction`() {
        val number = setting(SettingType.NUMBER)
        assertEquals(-1.5, number.valueOf(" -1.5 "))
        assertEquals("Must be a number", number.problemWithInput("1,5"))
        assertEquals("Must be a number", number.problemWithInput("NaN"))
        assertEquals("50", number.inputFor(50.0))
        assertEquals("0.25", number.inputFor(0.25))
    }

    @Test
    fun `an empty field uses the default or must be filled in`() {
        SettingType.entries.filter { it != SettingType.BOOLEAN }.forEach {
            assertEquals("$it", "Must be filled in", setting(it).problemWithInput(""))
        }
        val withDefault = setting(SettingType.NUMBER, default = 5.0)
        assertNull(withDefault.problemWithInput(""))
        assertNull(withDefault.valueOf(""))
        // Text can be emptied on purpose if it has a default
        assertEquals("", setting(SettingType.TEXT, default = "x").valueOf(""))
    }

    @Test
    fun `addresses and choices are checked`() {
        val url = setting(SettingType.URL)
        assertEquals("http://192.168.1.5:8123", url.valueOf(" http://192.168.1.5:8123 "))
        assertNull(url.problemWithInput("http://192.168.1.5:8123"))
        assertEquals("Must be an address starting with http:// or https://", url.problemWithInput("192.168.1.5"))
        assertNull(setting(SettingType.CHOICE).problemWithInput("b"))
        assertEquals("Must be one of: a, b", setting(SettingType.CHOICE).problemWithInput("c"))
    }

    @Test
    fun `missing settings are those without a usable value or default`() {
        val automation = Automation(
            name = "x", triggers = emptyList(), script = "",
            settings = listOf(
                Setting("filled", SettingType.TEXT, "A"),
                Setting("secret", SettingType.SECRET, "B"),
                Setting("default", SettingType.NUMBER, "C", 1.0),
                Setting("empty", SettingType.URL, "D")
            ),
            settingValues = mapOf("filled" to "x", "secret" to "encrypted")
        )
        assertEquals(listOf("empty"), automation.missingSettings().map { it.key })
    }

    @Test
    fun `permissions are described in plain words`() {
        val permissions = Permissions(
            network = setOf("api.example.com", "*.example.org", "http://10.0.0.2", "*", "setting:server"),
            granted = setOf(Permission.NOTIFY, Permission.DEVICE_INFO)
        )
        assertEquals(
            listOf(
                PermissionSummary("Connect to api.example.com"),
                PermissionSummary("Connect to any site under example.org"),
                PermissionSummary("Connect to 10.0.0.2, without encryption", isWarning = true),
                PermissionSummary("Connect to any website or server", isWarning = true),
                PermissionSummary("Connect to the address in \"My server\""),
                PermissionSummary("Show notifications"),
                PermissionSummary("Read the battery, network, sound and screen settings")
            ),
            permissions.summarize(listOf(Setting("server", SettingType.URL, "My server")))
        )
        assertEquals(emptyList<PermissionSummary>(), Permissions().summarize(emptyList()))
    }

    @Test
    fun `triggers being edited survive being saved`() =
        assertEquals(TRIGGER_TYPES, AutomationJson.decodeTriggers(AutomationJson.encodeTriggers(TRIGGER_TYPES)))
}
