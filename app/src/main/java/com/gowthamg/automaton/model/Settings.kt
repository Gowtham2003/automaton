package com.gowthamg.automaton.model

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class SettingType(val key: String) {
    TEXT("text"),
    NUMBER("number"),
    BOOLEAN("boolean"),
    CHOICE("choice"),
    /** An http or https address. The network permission can refer to its host. */
    URL("url"),
    SECRET("secret")
}

/**
 * One field of an automation's settings form; see docs/automation-format.md. Values are a Double
 * for numbers, a Boolean for booleans and a String otherwise.
 */
data class Setting(
    val key: String,
    val type: SettingType,
    val label: String,
    /** Null if the user has to fill it in. */
    val default: Any? = null,
    val options: List<String> = emptyList()
) {
    /** What's wrong with [value], or null if it can be used. */
    fun problemWith(value: Any?): String? = when (type) {
        SettingType.TEXT -> if (value is String) null else "Must be text"
        SettingType.SECRET -> if (value is String && value.isNotEmpty()) null else "Must be filled in"
        SettingType.NUMBER -> if (value is Double && value.isFinite()) null else "Must be a number"
        SettingType.BOOLEAN -> if (value is Boolean) null else "Must be true or false"
        SettingType.CHOICE -> if (value in options) null else "Must be one of: ${options.joinToString()}"
        SettingType.URL ->
            if (value is String && Permissions.hostOf(value) != null) null
            else "Must be an address starting with http:// or https://"
    }

    /** The value for what was typed in the form, or null to use the default. May still have a [problemWith]. */
    fun valueOf(input: String): Any? = when (type) {
        SettingType.TEXT -> input.takeUnless { it.isBlank() && default == null }
        SettingType.BOOLEAN -> input.toBoolean()
        SettingType.NUMBER -> input.trim().ifEmpty { null }?.let { it.toDoubleOrNull() ?: it }
        SettingType.URL -> input.trim().ifEmpty { null }
        SettingType.CHOICE, SettingType.SECRET -> input.ifEmpty { null }
    }

    /** What to show below the field, or null if [input] can be saved. */
    fun problemWithInput(input: String): String? {
        val value = valueOf(input) ?: return if (default == null) "Must be filled in" else null
        return problemWith(value)
    }

    /** How a saved value or default is shown in the form. */
    fun inputFor(value: Any?): String = when (value) {
        null -> ""
        is Double -> if (value % 1 == 0.0 && abs(value) < 1e15) value.toLong().toString() else value.toString()
        else -> value.toString()
    }

    fun toJson(): JSONObject = JSONObject()
        .put("key", key)
        .put("type", type.key)
        .put("label", label)
        .putOpt("default", default)
        .apply { if (type == SettingType.CHOICE) put("options", JSONArray(options)) }

    companion object {
        private val KEY = Regex("[A-Za-z][A-Za-z0-9_]*")

        /** Throws, naming the problem, on anything it doesn't understand. */
        fun listFromJson(array: JSONArray): List<Setting> {
            val settings = List(array.length()) { fromJson(array.getJSONObject(it)) }
            val repeated = settings.groupBy { it.key }.filterValues { it.size > 1 }.keys
            require(repeated.isEmpty()) { "Setting used twice: ${repeated.joinToString()}" }
            return settings
        }

        private fun fromJson(json: JSONObject): Setting {
            val key = json.requireString("key")
            require(KEY.matches(key)) { "Invalid setting key: $key" }
            val typeKey = json.requireString("type")
            val type = SettingType.entries.firstOrNull { it.key == typeKey }
            requireNotNull(type) { "Unknown type for the setting \"$key\": $typeKey" }

            val options = if (type == SettingType.CHOICE) {
                val array = json.optJSONArray("options")
                val values = List(array?.length() ?: 0) { array?.get(it) as? String }.filterNotNull()
                require(values.isNotEmpty() && values.size == array?.length()) {
                    "The setting \"$key\" needs a list of text options"
                }
                values
            } else emptyList()

            // A switch always has a position, so there is nothing for the user to fill in
            val default = if (json.isNull("default")) false.takeIf { type == SettingType.BOOLEAN }
                else json.get("default").let { if (it is Number) it.toDouble() else it }
            val setting = Setting(key, type, json.requireString("label"), default, options)
            if (default != null) {
                require(type != SettingType.SECRET) { "The secret setting \"$key\" can't have a default" }
                setting.problemWith(default)?.let { throw IllegalArgumentException("Default of the setting \"$key\": $it") }
            }
            return setting
        }
    }
}

/**
 * The values a script gets: what the user entered, else the defaults. Settings that still have to
 * be filled in are left out. [decrypt] returns null for a secret that can no longer be read.
 */
fun Automation.effectiveSettings(decrypt: (String) -> String?): Map<String, Any> = buildMap {
    settings.forEach { setting ->
        val saved = settingValues[setting.key]
        val value = if (setting.type == SettingType.SECRET) (saved as? String)?.let(decrypt) else saved
        // An update may have changed a setting's type or options, making the saved value unusable
        val usable = value?.takeIf { setting.problemWith(it) == null } ?: setting.default
        if (usable != null) put(setting.key, usable)
    }
}

/** Settings the user still has to fill in before the automation can run. */
fun Automation.missingSettings(): List<Setting> {
    val filledIn = effectiveSettings(decrypt = { it }).keys  // whether a secret can be read is only checked in a run
    return settings.filter { it.key !in filledIn }
}

/** Android's getString turns other types into text; this doesn't. */
internal fun JSONObject.requireString(key: String): String {
    require(has(key)) { "\"$key\" is missing" }
    return requireNotNull(get(key) as? String) { "\"$key\" must be text" }
}
