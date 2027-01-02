package com.gowthamg.automaton.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import com.gowthamg.automaton.model.ActionJson
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.BatteryCondition
import com.gowthamg.automaton.model.ConditionJson
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.PluginInfo
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SunEvent
import com.gowthamg.automaton.model.TILE_SLOTS
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.tagId
import com.gowthamg.automaton.model.toScript
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

private lateinit var storeFile: File

// A file that can't be parsed is copied aside before it is replaced. If the copy fails, this throws, so
// the file stays as it is
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "automations",
    corruptionHandler = ReplaceFileCorruptionHandler {
        val copy = File("${storeFile.path}.$DAMAGED-${System.currentTimeMillis()}")
        storeFile.copyTo(copy)
        preferencesOf(stringPreferencesKey(DAMAGED) to copy.name)
    }
)

private val KEY_LIST = stringPreferencesKey("list")

/** Starts the key of a list, or the name of a file, that was damaged and set aside. */
private const val DAMAGED = "damaged"

class AutomationStore(private val context: Context) {

    init {
        storeFile = context.preferencesDataStoreFile("automations")
    }

    suspend fun load(): List<Automation> {
        val json = context.dataStore.data.first()[KEY_LIST] ?: return emptyList()
        return AutomationJson.decode(json)
    }

    /** Keeps what [load] couldn't read, and sets a damaged list aside instead of overwriting it. */
    suspend fun save(automations: List<Automation>) {
        context.dataStore.edit { prefs ->
            val stored = prefs[KEY_LIST]
            if (stored != null && AutomationJson.isDamaged(stored)) {
                prefs[stringPreferencesKey("$DAMAGED-${System.currentTimeMillis()}")] = stored
            }
            prefs[KEY_LIST] = AutomationJson.encode(automations, stored)
        }
    }

    /**
     * The IDs of all saved automations, also those [load] can't read. Null if something was damaged, since
     * then not all of them are known.
     */
    suspend fun savedIds(): List<String>? {
        val prefs = context.dataStore.data.first()
        if (prefs.asMap().keys.any { it.name.startsWith(DAMAGED) }) return null
        return AutomationJson.ids(prefs[KEY_LIST] ?: return emptyList())
    }
}

object AutomationJson {

    fun encode(automations: List<Automation>): String =
        JSONArray(automations.map { it.toJson() }).toString()

    /**
     * [automations], followed by the entries of the [stored] list that can't be read, as they were. A newer
     * version may be able to read them. One with the ID of a saved automation is replaced by it.
     */
    fun encode(automations: List<Automation>, stored: String?): String {
        val array = JSONArray(automations.map { it.toJson() })
        val saved = automations.map { it.id }.toSet()
        entries(stored.orEmpty()).orEmpty()
            .filter { entry -> (entry as? JSONObject)?.let { it.toAutomation() == null && it.optString("id") !in saved } ?: true }
            .forEach { array.put(it) }
        return array.toString()
    }

    /** Entries that can't be read (e.g. an unknown trigger type) are skipped. */
    fun decode(json: String): List<Automation> =
        entries(json).orEmpty().mapNotNull { (it as? JSONObject)?.toAutomation() }

    /** Whether [json] isn't a list at all, so none of its entries can be told apart. */
    fun isDamaged(json: String): Boolean = entries(json) == null

    /** The IDs of all entries, readable or not, or null if the list is damaged. */
    fun ids(json: String): List<String>? =
        entries(json)?.mapNotNull { (it as? JSONObject)?.optString("id")?.ifEmpty { null } }

    private fun entries(json: String): List<Any>? = try {
        val array = JSONArray(json)
        List(array.length()) { array.get(it) }
    } catch (e: JSONException) {
        null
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
        .put("opensWithoutTap", opensWithoutTap)
        .put("putBack", putBack)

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
                                               .putOpt("until", until)
        is Trigger.Sun          -> JSONObject().put("type", "Sun")
                                               .put("event", event.name)
                                               .put("offset", offset)
                                               .putOpt("latitude", latitude)
                                               .putOpt("longitude", longitude)
                                               .putOpt("untilOffset", untilOffset)
        is Trigger.Interval     -> JSONObject().put("type", "Interval")
                                               .put("minutes", minutes)
        is Trigger.PhoneStart   -> JSONObject().put("type", "PhoneStart")
        is Trigger.BatteryLevel -> JSONObject().put("type", "BatteryLevel")
                                               .put("threshold", threshold)
                                               .put("condition", condition.name)
        is Trigger.Charger      -> JSONObject().put("type", "Charger")
                                               .put("connected", connected)
                                               .apply { if (source != PlugType.ANY) put("source", source.name) }
        is Trigger.Screen       -> JSONObject().put("type", "Screen")
                                               .put("state", state.name)
        is Trigger.UsbDevice    -> JSONObject().put("type", "UsbDevice")
                                               .put("connected", connected)
        is Trigger.Vpn          -> JSONObject().put("type", "Vpn")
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
        is Trigger.TextMessage  -> JSONObject().put("type", "TextMessage")
                                               .put("from", from)
                                               .put("words", words)
                                               .put("any", any)
        is Trigger.CalendarEvent -> JSONObject().put("type", "CalendarEvent")
                                               .put("atStart", atStart)
                                               .put("offset", offset)
                                               .put("calendar", calendar)
                                               .put("account", account)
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
            tileSlot = optInt("tileSlot").takeIf { it in TILE_SLOTS },
            opensWithoutTap = optBoolean("opensWithoutTap"),
            putBack = optBoolean("putBack"),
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
        "DailyTime"     -> Trigger.DailyTime(
            getInt("hour"), getInt("minute"), optBoolean("exact"),
            if (has("until")) getInt("until") else null
        )
        "Interval"      -> Trigger.Interval(getInt("minutes"))
        "Sun"           -> SunEvent.entries.firstOrNull { it.name == getString("event") }?.let {
            Trigger.Sun(
                it, getInt("offset"),
                if (has("latitude")) getDouble("latitude") else null,
                if (has("longitude")) getDouble("longitude") else null,
                if (has("untilOffset")) getInt("untilOffset") else null
            )
        }
        "PhoneStart"    -> Trigger.PhoneStart
        "BatteryLevel"  -> Trigger.BatteryLevel(
            threshold = getInt("threshold"),
            condition = runCatching { BatteryCondition.valueOf(getString("condition")) }
                            .getOrDefault(BatteryCondition.BELOW)
        )
        "Charger"       -> PlugType.entries.firstOrNull { it.name == optString("source", PlugType.ANY.name) }
                            ?.let { Trigger.Charger(getBoolean("connected"), it) }
        "Screen"        -> ScreenState.entries.firstOrNull { it.name == getString("state") }?.let { Trigger.Screen(it) }
        "UsbDevice"     -> Trigger.UsbDevice(getBoolean("connected"))
        "Vpn"           -> Trigger.Vpn(getBoolean("connected"))
        "Headphones"    -> Trigger.Headphones(getBoolean("connected"))
        "Bluetooth"     -> Trigger.Bluetooth(getString("address"), getString("name"), getBoolean("connected"))
        "Nfc"           -> Trigger.Nfc(getString("tagId"), getString("name"))
        "AppNotification" -> Trigger.AppNotification(getString("app"), getString("words"))
        "TextMessage"   -> Trigger.TextMessage(getString("from"), getString("words"), getBoolean("any"))
        "CalendarEvent" -> Trigger.CalendarEvent(
            getBoolean("atStart"), getInt("offset"), getString("calendar"), getString("account"), getString("words")
        )
        else -> null  // unknown type: skip gracefully
    }
}
