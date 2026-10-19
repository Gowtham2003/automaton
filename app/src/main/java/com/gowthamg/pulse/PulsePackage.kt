package com.gowthamg.pulse

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The message can be shown to the user. */
class InvalidPackageException(message: String) : Exception(message)

/** Where an installed automation came from. [id] identifies updates but proves nothing about the author. */
data class PluginInfo(
    val id: String,
    val version: Int,
    val description: String = "",
    val author: String = "",
    val license: String = "",
    val homepage: String = "",
    /** Set only for packages bundled with the app, never from the manifest. */
    val official: Boolean = false
)

/** A `.pulse` file that has been read and checked; see docs/automation-format.md. */
class PulsePackage(
    val name: String,
    val info: PluginInfo,
    val triggers: List<Trigger>,
    val permissions: Permissions,
    val settings: List<Setting>,
    val script: String,
    val readme: String?,
    val licenseText: String?,
    val icon: ByteArray?,
    /** Unknown manifest fields and files, to show before installing. */
    val warnings: List<String>
) {
    /** Installed turned off, so the user can review and set it up first. */
    fun toAutomation(official: Boolean = false) = Automation(
        name = name,
        triggers = triggers,
        script = script,
        enabled = false,
        permissions = permissions,
        settings = settings,
        plugin = info.copy(official = official)
    )

    companion object {
        const val FORMAT = 1
        const val MAX_BYTES = 1024 * 1024

        private const val MANIFEST = "manifest.json"
        private const val MAX_NAME_LENGTH = 60
        private val ID = Regex("[a-z0-9_-]+(\\.[a-z0-9_-]+)+")
        private val SCRIPT_NAME = Regex("[A-Za-z0-9._-]+\\.js")
        private val FIELDS = setOf(
            "format", "id", "name", "version", "triggers", "main", "description",
            "author", "license", "homepage", "permissions", "settings"
        )

        /** Reads in memory and never uses names from the archive as paths. Doesn't close [input]. */
        fun read(input: InputStream): PulsePackage = try {
            val files = unzip(readLimited(input))
            val manifest = files[MANIFEST] ?: throw InvalidPackageException(
                if (files.keys.any { it.endsWith("/$MANIFEST") }) "$MANIFEST must be at the top level, not in a folder"
                else "Not a Pulse package: it has no $MANIFEST"
            )
            parse(JSONObject(manifest.decode(MANIFEST)), files)
        } catch (e: IllegalArgumentException) {
            throw InvalidPackageException(e.message ?: "Invalid $MANIFEST")
        } catch (e: JSONException) {
            throw InvalidPackageException("Invalid $MANIFEST: ${e.message}")
        } catch (_: StackOverflowError) {
            // org.json parses recursively, so deep nesting would otherwise crash the app
            throw InvalidPackageException("Invalid $MANIFEST: nested too deeply")
        }

        /**
         * A package of [automation] to share, described by [info]. Leaves out the user's setting
         * values and Wi-Fi names. Throws [InvalidPackageException] if it couldn't be installed again.
         */
        fun write(automation: Automation, info: PluginInfo, permissions: Permissions): ByteArray {
            val manifest = JSONObject()
                .put("format", FORMAT)
                .put("id", info.id)
                .put("name", automation.name)
                .put("version", info.version)
                .put("triggers", JSONArray(automation.triggers.map { triggerJson(it) }))
                .put("permissions", permissions.toJson())
                .put("settings", JSONArray(automation.settings.map { it.toJson() }))
            mapOf(
                "description" to info.description,
                "author" to info.author,
                "license" to info.license,
                "homepage" to info.homepage
            ).forEach { (field, value) -> if (value.isNotEmpty()) manifest.put(field, value) }

            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zip ->
                listOf(MANIFEST to manifest.toString(2), "main.js" to automation.script).forEach { (name, text) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                    zip.closeEntry()
                }
            }
            return out.toByteArray().also { read(it.inputStream()) }
        }

        fun readLimited(input: InputStream): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return out.toByteArray()
                out.write(buffer, 0, count)
                if (out.size() > MAX_BYTES) throw InvalidPackageException("The package is larger than 1 MB")
            }
        }

        private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
            val files = mutableMapOf<String, ByteArray>()
            var total = 0
            try {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val content = readLimited(zip)
                        total += content.size
                        if (total > MAX_BYTES) throw InvalidPackageException("The package is larger than 1 MB when unpacked")
                        if (files.put(entry.name, content) != null) {
                            throw InvalidPackageException("The package contains ${entry.name} twice")
                        }
                    }
                }
            } catch (_: IOException) {
                throw InvalidPackageException("The file is damaged or not a zip archive")
            }
            return files
        }

        private fun ByteArray.decode(name: String): String = try {
            decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            throw InvalidPackageException("$name isn't UTF-8 text")
        }

        private fun parse(json: JSONObject, files: Map<String, ByteArray>): PulsePackage {
            val format = json.requireInt("format")
            require(format == FORMAT) { "This package uses format $format; this version of Pulse supports $FORMAT" }

            val id = json.requireString("id")
            require(ID.matches(id)) { "\"id\" must look like io.github.you.name, in lowercase" }
            val name = json.requireString("name").trim()
            require(name.isNotEmpty() && name.length <= MAX_NAME_LENGTH && name.none { it.isISOControl() }) {
                "\"name\" must be one line of 1 to $MAX_NAME_LENGTH characters"
            }
            val version = json.requireInt("version")
            require(version >= 1) { "\"version\" must be 1 or higher" }
            val homepage = json.optionalString("homepage")
            require(homepage.isEmpty() || Permissions.hostOf(homepage) != null) {
                "\"homepage\" must be an http or https address"
            }

            val triggerArray = json.getJSONArray("triggers")
            require(triggerArray.length() > 0) { "At least one trigger is needed" }
            val triggers = List(triggerArray.length()) { trigger(triggerArray.getJSONObject(it)) }.distinct()

            val settings = if (json.has("settings")) Setting.listFromJson(json.getJSONArray("settings")) else emptyList()
            val permissions =
                if (json.has("permissions")) Permissions.fromJson(json.getJSONObject("permissions")) else Permissions()
            val urlKeys = settings.filter { it.type == SettingType.URL }.map { it.key }.toSet()
            val badKeys = permissions.settingKeys - urlKeys
            require(badKeys.isEmpty()) {
                "The network permission refers to ${badKeys.joinToString()}, which isn't a setting of type \"url\""
            }

            val main = if (json.has("main")) json.requireString("main") else "main.js"
            require(SCRIPT_NAME.matches(main)) { "\"main\" must name a .js file at the top level" }
            val script = requireNotNull(files[main]) { "The script $main is missing" }

            val knownFiles = setOf(MANIFEST, main, "README.md", "LICENSE", "icon.png")
            return PulsePackage(
                name = name,
                info = PluginInfo(
                    id, version,
                    description = json.optionalString("description"),
                    author = json.optionalString("author"),
                    license = json.optionalString("license"),
                    homepage = homepage
                ),
                triggers = triggers,
                permissions = permissions,
                settings = settings,
                script = script.decode(main),
                readme = files["README.md"]?.decode("README.md"),
                licenseText = files["LICENSE"]?.decode("LICENSE"),
                icon = files["icon.png"],
                warnings = json.keys().asSequence().filter { it !in FIELDS }.map { "Unknown manifest field: $it" }.toList() +
                    files.keys.filter { it !in knownFiles }.map { "Unused file: $it" }
            )
        }

        private fun triggerJson(trigger: Trigger): JSONObject = when (trigger) {
            is Trigger.Manual -> JSONObject().put("type", "manual")
            is Trigger.Share -> JSONObject().put("type", "share")
            is Trigger.NetworkChange -> JSONObject().put("type", "network")
            // Without the name, which can reveal where the user lives
            is Trigger.Wifi -> JSONObject().put("type", "wifi").put("connected", trigger.connected)
            is Trigger.DailyTime ->
                JSONObject().put("type", "dailyTime").put("hour", trigger.hour).put("minute", trigger.minute)
            is Trigger.Interval -> JSONObject().put("type", "interval").put("minutes", trigger.minutes)
            is Trigger.BatteryLevel -> JSONObject().put("type", "battery")
                .put("condition", trigger.condition.label)
                .put("threshold", trigger.threshold)
            is Trigger.Charger -> JSONObject().put("type", "charger").put("connected", trigger.connected)
        }

        private fun trigger(json: JSONObject): Trigger = when (val type = json.requireString("type")) {
            "manual" -> Trigger.Manual
            "share" -> Trigger.Share
            "network" -> Trigger.NetworkChange
            "wifi" -> {
                val ssid = json.optionalString("ssid")
                require(ssid.length <= 32 && ssid.none { it.isISOControl() }) {
                    "\"ssid\" must be one line of at most 32 characters"
                }
                Trigger.Wifi(ssid, json.requireBoolean("connected"))
            }
            "dailyTime" -> Trigger.DailyTime(json.requireInt("hour", 0..23), json.requireInt("minute", 0..59))
            "interval" -> Trigger.Interval(json.requireInt("minutes"))
            "battery" -> {
                val label = json.requireString("condition")
                val condition = BatteryCondition.entries.firstOrNull { it.label == label }
                requireNotNull(condition) { "Unknown battery condition: $label" }
                Trigger.BatteryLevel(json.requireInt("threshold", 1..99), condition)
            }
            "charger" -> Trigger.Charger(json.requireBoolean("connected"))
            else -> throw IllegalArgumentException("Unknown trigger type: $type")
        }

        private fun JSONObject.optionalString(key: String) = if (has(key)) requireString(key).trim() else ""

        private fun JSONObject.requireBoolean(key: String): Boolean =
            requireNotNull(opt(key) as? Boolean) { "\"$key\" must be true or false" }

        /** Android's getInt accepts text and rounds fractions; this doesn't. */
        private fun JSONObject.requireInt(key: String, range: IntRange = 0..Int.MAX_VALUE): Int {
            require(has(key)) { "\"$key\" is missing" }
            val value = requireNotNull(get(key) as? Int) { "\"$key\" must be a whole number" }
            require(value in range) { "\"$key\" is out of range: $value" }
            return value
        }
    }
}
