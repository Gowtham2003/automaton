package com.gowthamg.automaton.plugin

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.toScript
import com.gowthamg.automaton.model.Action
import com.gowthamg.automaton.model.Condition
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PluginInfo
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.missingSettings
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val city = Setting("city", SettingType.TEXT, "City")
    private val token = Setting("token", SettingType.SECRET, "Token")

    private val own = Automation(
        id = "own", name = "Desk", script = "log()",
        triggers = listOf(Trigger.Nfc("04A1", "Desk"), Trigger.AppNotification("com.chat", "Priya"), Trigger.PhoneStart),
        conditions = Condition.Group(conditions = listOf(Condition.Wifi("Home", connected = true)))
    )
    private val plugin = Automation(
        id = "plugin", name = "Weather", triggers = listOf(Trigger.Interval(60)), script = "w()",
        permissions = Permissions(setOf("a.com")), settings = listOf(city, token),
        settingValues = mapOf("city" to "Chennai", "token" to "encrypted"),
        plugin = PluginInfo("a.b", 1), tileSlot = 2
    )

    private fun read(bytes: ByteArray) = Backup.read(bytes.inputStream())

    private fun problem(text: String) =
        assertThrows(InvalidPackageException::class.java) { read(text.toByteArray()) }.message.orEmpty()

    @Test fun everythingButSecretsIsRestored() {
        val storage = mapOf("own" to mapOf("list" to "[\"a\\n\"]", "n" to "1"))
        val bytes = Backup(123, listOf(own, plugin), storage).encode()
        assertFalse("encrypted" in bytes.decodeToString())

        val backup = read(bytes)
        assertEquals(123, backup.createdAt)
        assertEquals(listOf(own, plugin.copy(settingValues = mapOf("city" to "Chennai"))), backup.automations)
        assertEquals(storage, backup.storage)
        assertEquals(0, backup.unreadable)
    }

    @Test fun onAnotherPhoneMissingSecretsTurnItOff() {
        val saved = read(Backup(0, listOf(own, plugin), emptyMap()).encode()).automations
        assertEquals(own, saved[0].restoredOver(null))
        val restored = saved[1].restoredOver(null)
        assertFalse(restored.enabled)
        assertNull("the tile isn't in the panel there", restored.tileSlot)
        assertEquals(listOf(token), restored.missingSettings())
    }

    @Test fun whatOnlyThisPhoneHasIsKept() {
        val saved = read(Backup(0, listOf(plugin), emptyMap()).encode()).automations.single()
        // Installed again since, so it has another ID
        val current = plugin.copy(id = "new", name = "Changed", settingValues = mapOf("city" to "Delhi", "token" to "newer"), tileSlot = 4)
        assertEquals(current, listOf(own, current).replacedBy(saved))
        assertEquals(
            plugin.copy(id = "new", settingValues = mapOf("city" to "Chennai", "token" to "newer"), tileSlot = 4),
            saved.restoredOver(current)
        )
        assertNull(listOf(own).replacedBy(saved))
    }

    @Test fun automationsFromTheFutureAreCounted() {
        val json = JSONObject(Backup(0, listOf(own, plugin), emptyMap()).encode().decodeToString())
        json.getJSONArray("automations").getJSONObject(0).put("triggers", JSONArray("""[{"type":"Teleport"}]"""))
        val backup = read(json.toString().toByteArray())
        assertEquals(listOf("plugin"), backup.automations.map { it.id })
        assertEquals(1, backup.unreadable)
    }

    @Test fun backupsFromWhenTheAppWasCalledPulseAreRead() {
        val official = plugin.copy(settingValues = emptyMap(), plugin = PluginInfo("com.gowthamg.pulse.rain-alert", 1, author = "Pulse"))
        val old = Backup(123, listOf(own, official), emptyMap()).encode().decodeToString()
            .replace("automatonBackup", "pulseBackup")
        assertTrue("pulseBackup" in old)
        assertEquals(
            listOf(own, official.copy(plugin = PluginInfo("com.gowthamg.automaton.rain-alert", 1, author = "Automaton"))),
            read(old.toByteArray()).automations
        )
    }

    @Test fun otherFilesAreRefused() {
        listOf("", "PK\u0003\u0004", "{}", "[1]", "{\"automatonBackup\":1}", "[".repeat(200_000)).forEach {
            assertTrue(problem(it), "isn't an Automaton backup" in problem(it))
        }
        assertTrue("newer" in problem("{\"automatonBackup\":2}"))
    }

    @org.junit.Test
    fun aBackupTooLargeToRestoreIsNotMade() {
        val backup = Backup(0, emptyList(), mapOf("a" to mapOf("k" to "x".repeat(21 * 1024 * 1024))))
        org.junit.Assert.assertThrows(InvalidPackageException::class.java) { backup.encode() }
    }

    @Test fun runningARoutineFollowsOneThatKeepsItsIdOnThePhone() {
        val actions = listOf(Action.RunRoutine("plugin"))
        val caller = Automation(
            id = "caller", name = "Morning", triggers = listOf(Trigger.Manual),
            script = actions.toScript(), actions = actions
        )
        val installedAgain = plugin.copy(id = "new")
        // The caller comes first, before the routine it names has been looked at
        val backup = Backup(1, listOf(caller, plugin), mapOf("plugin" to mapOf("n" to "1")))

        val restored = backup.restoredInto(listOf(installedAgain))

        assertEquals(listOf("caller", "new"), restored.map { it.first.id })
        assertEquals(listOf(Action.RunRoutine("new")), restored[0].first.actions)
        assertEquals(listOf(Action.RunRoutine("new")).toScript(), restored[0].first.script)
        assertEquals(mapOf("n" to "1"), restored[1].second)
    }

    @Test fun restoringLeavesCodeAndUnchangedIdsAsTheyAre() {
        val byHand = own.copy(script = "atm.routine.run('plugin')")
        val actions = listOf(Action.RunRoutine("elsewhere"))
        val caller = own.copy(id = "caller", script = actions.toScript(), actions = actions)
        val restored = Backup(1, listOf(byHand, caller), emptyMap()).restoredInto(listOf(plugin)).map { it.first }
        assertEquals(listOf(byHand, caller), restored)
    }
}
