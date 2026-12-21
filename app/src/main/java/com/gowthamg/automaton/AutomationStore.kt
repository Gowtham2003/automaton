package com.gowthamg.automaton

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "automations")

private val KEY_LIST = stringPreferencesKey("list")

class AutomationStore(private val context: Context) {

    suspend fun load(): List<Automation> {
        val json = context.dataStore.data.first()[KEY_LIST] ?: return emptyList()
        return AutomationJson.decode(json)
    }

    suspend fun save(automations: List<Automation>) {
        context.dataStore.edit { prefs -> prefs[KEY_LIST] = AutomationJson.encode(automations) }
    }
}

object AutomationJson {

    fun encode(automations: List<Automation>): String =
        JSONArray(automations.map { it.toJson() }).toString()

    /** Entries that can't be read (e.g. an unknown trigger type) are skipped. */
    fun decode(json: String): List<Automation> = try {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { array.optJSONObject(it)?.toAutomation() }
    } catch (e: Exception) {
        emptyList()
    }

    fun encodeTriggers(triggers: List<Trigger>): String = JSONArray(triggers.map { it.toJson() }).toString()

    fun decodeTriggers(json: String): List<Trigger> =
        JSONArray(json).let { array -> List(array.length()) { array.getJSONObject(it).toTrigger() } }.filterNotNull()

    private fun Automation.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("triggers", JSONArray(triggers.map { it.toJson() }))
        .put("conditions", ConditionJson.encode(conditions))
        .put("script", script)
        .putOpt("actions", actions?.let { ActionJson.encode(it) })
        .put("enabled", enabled)
        .putOpt("permissions", permissions?.toJson())
        .put("settings", JSONArray(settings.map { it.toJson() }))
        .put("settingValues", JSONObject(settingValues))
        .putOpt("plugin", plugin?.toJson())
        .putOpt("exportedAs", exportedAs?.toJson())
        .putOpt("tileSlot", tileSlot)

    private fun PluginInfo.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("version", version)
        .put("description", description)
        .put("author", author)
        .put("license", license)
        .put("homepage", homepage)
        .put("summary", summary)
        .put("official", official)

    private fun Trigger.toJson(): JSONObject = when (this) {
        is Trigger.Manual       -> JSONObject().put("type", "Manual")
        is Trigger.Share        -> JSONObject().put("type", "Share")
        is Trigger.NetworkChange -> JSONObject().put("type", "NetworkChange")
        is Trigger.Wifi         -> JSONObject().put("type", "Wifi")
                                               .put("ssid", ssid)
                                               .put("connected", connected)
        is Trigger.DailyTime    -> JSONObject().put("type", "DailyTime")
                                               .put("hour", hour)
                                               .put("minute", minute)
                                               .put("exact", exact)
        is Trigger.Interval     -> JSONObject().put("type", "Interval")
                                               .put("minutes", minutes)
        is Trigger.PhoneStart   -> JSONObject().put("type", "PhoneStart")
        is Trigger.BatteryLevel -> JSONObject().put("type", "BatteryLevel")
                                               .put("threshold", threshold)
                                               .put("condition", condition.name)
        is Trigger.Charger      -> JSONObject().put("type", "Charger")
                                               .put("connected", connected)
        is Trigger.Headphones   -> JSONObject().put("type", "Headphones")
                                               .put("connected", connected)
        is Trigger.Bluetooth    -> JSONObject().put("type", "Bluetooth")
                                               .put("address", address)
                                               .put("name", name)
                                               .put("connected", connected)
        is Trigger.Nfc          -> JSONObject().put("type", "Nfc")
                                               .put("tagId", tagId)
                                               .put("name", name)
        is Trigger.AppNotification -> JSONObject().put("type", "AppNotification")
                                               .put("app", app)
                                               .put("words", words)
    }

    private fun JSONObject.toAutomation(): Automation? = runCatching {
        // With actions this version doesn't know, the saved script still works as code
        val actions = optJSONArray("actions")?.let { runCatching { ActionJson.decode(it) }.getOrNull() }
        Automation(
            id       = getString("id"),
            name     = getString("name"),
            triggers = triggerObjects().map { it.toTrigger() ?: return null },
            script   = actions?.toScript() ?: getString("script"),
            actions  = actions,
            enabled  = optBoolean("enabled", true),
            // Unreadable permissions must drop the automation, not leave it unrestricted
            permissions = if (has("permissions")) Permissions.fromJson(getJSONObject("permissions")) else null,
            settings = optJSONArray("settings")?.let { Setting.listFromJson(it) } ?: emptyList(),
            settingValues = optJSONObject("settingValues")?.let { values ->
                values.keys().asSequence().associateWith { key ->
                    values.get(key).let { if (it is Number) it.toDouble() else it }
                }
            } ?: emptyMap(),
            plugin = if (has("plugin")) getJSONObject("plugin").toPluginInfo() else null,
            exportedAs = optJSONObject("exportedAs")?.toPluginInfo(),
            tileSlot = optInt("tileSlot").takeIf { it in Tiles.SLOTS },
            // As for permissions: without its conditions it would run when it shouldn't
            conditions = if (has("conditions")) ConditionJson.decode(getJSONObject("conditions")) else NO_CONDITIONS
        )
    }.getOrNull()

    private fun JSONObject.toPluginInfo() = PluginInfo(
        id          = getString("id"),
        version     = getInt("version"),
        description = optString("description"),
        author      = optString("author"),
        license     = optString("license"),
        homepage    = optString("homepage"),
        summary     = optString("summary"),
        official    = optBoolean("official")
    )

    /** Automations saved before multiple triggers were supported have a single "trigger". */
    private fun JSONObject.triggerObjects(): List<JSONObject> =
        optJSONArray("triggers")?.let { array -> List(array.length()) { array.getJSONObject(it) } }
            ?: listOf(getJSONObject("trigger"))

    private fun JSONObject.toTrigger(): Trigger? = when (optString("type")) {
        "Manual"        -> Trigger.Manual
        "Share"         -> Trigger.Share
        "NetworkChange" -> Trigger.NetworkChange
        "Wifi"          -> Trigger.Wifi(getString("ssid"), getBoolean("connected"))
        "DailyTime"     -> Trigger.DailyTime(getInt("hour"), getInt("minute"), optBoolean("exact"))
        "Interval"      -> Trigger.Interval(getInt("minutes"))
        "PhoneStart"    -> Trigger.PhoneStart
        "BatteryLevel"  -> Trigger.BatteryLevel(
            threshold = getInt("threshold"),
            condition = runCatching { BatteryCondition.valueOf(getString("condition")) }
                            .getOrDefault(BatteryCondition.BELOW)
        )
        "Charger"       -> Trigger.Charger(getBoolean("connected"))
        "Headphones"    -> Trigger.Headphones(getBoolean("connected"))
        "Bluetooth"     -> Trigger.Bluetooth(getString("address"), getString("name"), getBoolean("connected"))
        "Nfc"           -> Trigger.Nfc(getString("tagId"), getString("name"))
        "AppNotification" -> Trigger.AppNotification(getString("app"), getString("words"))
        else -> null  // unknown type: skip gracefully
    }
}
