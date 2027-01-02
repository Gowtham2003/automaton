package com.gowthamg.automaton.plugin

import com.gowthamg.automaton.model.permissionsNeededBy
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Condition
import com.gowthamg.automaton.model.ConditionJson
import com.gowthamg.automaton.model.NO_CONDITIONS
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.PluginInfo
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.Setting
import com.gowthamg.automaton.model.SettingType
import com.gowthamg.automaton.model.SunEvent
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.cleaned
import com.gowthamg.automaton.model.contains
import com.gowthamg.automaton.model.optionalSsid
import com.gowthamg.automaton.model.requireBatteryCondition
import com.gowthamg.automaton.model.requireBoolean
import com.gowthamg.automaton.model.requireInt
import com.gowthamg.automaton.model.requireString
import com.gowthamg.automaton.model.withoutNames
import com.gowthamg.automaton.script.calls
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The message can be shown to the user. */
class InvalidPackageException(message: String) : Exception(message)

/** Runs `linkModules` of tools/linker: takes its request and gives its reply. */
typealias Linker = suspend (request: String) -> String

private val IMPORT_OR_EXPORT = Regex("""(?<![\w$.])(import|export)(?![\w$])""")

/** An `.automaton` file that has been read and checked; see docs/automation-format.md. */
class AutomatonPackage(
    val name: String,
    val info: PluginInfo,
    val triggers: List<Trigger>,
    val conditions: Condition.Group,
    val permissions: Permissions,
    val settings: List<Setting>,
    val script: String,
    val readme: String?,
    val licenseText: String?,
    val icon: ByteArray?,
    /** Unknown manifest fields and files, to show before installing. */
    val warnings: List<String>,
    val putBack: Boolean = false,
    /** The package's other scripts by path, until [linked] joins what [script] imports into it. */
    val modules: Map<String, String?> = emptyMap(),
    /** The file [script] is from. */
    private val main: String = "main.js"
) {
    /**
     * This package with the files its script imports joined into it, which it needs before it can be installed.
     * Throws [InvalidPackageException].
     */
    suspend fun linked(linker: Linker): AutomatonPackage {
        if (modules.isEmpty() && !IMPORT_OR_EXPORT.containsMatchIn(script)) return this
        // One that isn't text is null, for the linker to refuse only if it is imported
        val files = JSONObject().put(main, script)
        modules.forEach { (path, text) -> files.put(path, text ?: JSONObject.NULL) }
        val reply = linker(JSONObject().put("main", main).put("files", files).toString())
        val (joined, used) = try {
            val json = JSONObject(reply)
            if (json.has("error")) throw InvalidPackageException(json.getString("error"))
            val used = json.getJSONArray("used")
            json.getString("script") to List(used.length()) { used.getString(it) }.toSet()
        } catch (e: JSONException) {
            throw InvalidPackageException("The plugin's files couldn't be joined")
        }
        // Joining can make far more text than was read, and the 1 MB limit holds for what is stored
        if (joined.encodeToByteArray().size > MAX_BYTES) {
            throw InvalidPackageException("The joined script is larger than 1 MB")
        }
        return AutomatonPackage(
            name, info, triggers, conditions, permissions, settings, joined, readme, licenseText, icon,
            warnings - used.map { "Unused file: $it" }.toSet(), putBack
        )
    }

    /** Installed turned off, so the user can review and set it up first. */
    fun toAutomation(official: Boolean = false) = Automation(
        name = name,
        triggers = triggers,
        conditions = conditions,
        script = script,
        enabled = false,
        permissions = permissions,
        settings = settings,
        plugin = info.copy(official = official),
        putBack = putBack
    )

    companion object {
        const val FORMAT = 1
        /** Raised when the script API gets something new, which a package can then ask for with "minApi". */
        const val API_VERSION = 1
        const val MAX_BYTES = 1024 * 1024

        const val MAX_SUMMARY_LENGTH = 40

        private const val MANIFEST = "manifest.json"
        private const val MAX_NAME_LENGTH = 60
        private val ID = Regex("[a-z0-9_-]+(\\.[a-z0-9_-]+)+")
        private val CLOCK = Regex("([01][0-9]|2[0-3]):([0-5][0-9])")
        private val SCRIPT_NAME = Regex("[A-Za-z0-9._-]+\\.js")
        private val MODULE_PATH = Regex("([^/\\\\\\p{Cntrl}]+/)*[^/\\\\\\p{Cntrl}]+\\.js")
        private val FIELDS = setOf(
            "format", "id", "name", "version", "triggers", "putBack", "conditions", "main", "summary", "description",
            "author", "license", "homepage", "permissions", "settings", "minApi"
        )

        /** Reads in memory and never uses names from the archive as paths. Doesn't close [input]. */
        fun read(input: InputStream): AutomatonPackage = try {
            val files = unzip(readLimited(input))
            val manifest = files[MANIFEST] ?: throw InvalidPackageException(
                if (files.keys.any { it.endsWith("/$MANIFEST") }) "$MANIFEST must be at the top level, not in a folder"
                else "Not an Automaton package: it has no $MANIFEST"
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
         * values, Wi-Fi names, Bluetooth devices, the words to look for in notifications and texts, and who texts are from.
         * Throws [InvalidPackageException] if it couldn't be installed again.
         */
        fun write(automation: Automation, info: PluginInfo, permissions: Permissions): ByteArray {
            if (automation.script.calls("routine.run")) {
                throw InvalidPackageException("This routine runs another routine, which plugins can't do. Remove that to export it.")
            }
            val manifest = JSONObject()
                .put("format", FORMAT)
                .put("id", info.id)
                .put("name", automation.name)
                .put("version", info.version)
                .put("triggers", JSONArray(automation.triggers.map { triggerJson(it) }))
                .apply {
                    if (automation.putBack) put("putBack", true)
                    if (automation.conditions != NO_CONDITIONS) {
                        put("conditions", ConditionJson.encode(automation.conditions.withoutNames()))
                    }
                }
                .put("permissions", permissions.toJson())
                .put("settings", JSONArray(automation.settings.map { it.toJson() }))
            mapOf(
                "summary" to info.summary,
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

        fun readLimited(input: InputStream, maxBytes: Int = MAX_BYTES, what: String = "package"): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return out.toByteArray()
                out.write(buffer, 0, count)
                if (out.size() > maxBytes) {
                    throw InvalidPackageException("The $what is larger than ${maxBytes / (1024 * 1024)} MB")
                }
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

        private fun ByteArray.decode(name: String): String =
            textOrNull() ?: throw InvalidPackageException("$name isn't UTF-8 text")

        private fun ByteArray.textOrNull(): String? = try {
            decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            null
        }

        private fun parse(json: JSONObject, files: Map<String, ByteArray>): AutomatonPackage {
            val format = json.requireInt("format")
            require(format == FORMAT) { "This package uses format $format; this version of Automaton supports $FORMAT" }

            require(!json.has("minApi") || json.requireInt("minApi") <= API_VERSION) {
                "This package needs a newer version of Automaton"
            }

            val id = json.requireString("id")
            require(ID.matches(id)) { "\"id\" must look like io.github.you.name, in lowercase" }
            val name = json.requireString("name").trim()
            require(name.isNotEmpty() && name.length <= MAX_NAME_LENGTH && name.none { it.isISOControl() }) {
                "\"name\" must be one line of 1 to $MAX_NAME_LENGTH characters"
            }
            val version = json.requireInt("version")
            require(version >= 1) { "\"version\" must be 1 or higher" }
            val summary = json.optionalString("summary")
            require(summary.length <= MAX_SUMMARY_LENGTH && summary.none { it.isISOControl() }) {
                "\"summary\" must be one line of at most $MAX_SUMMARY_LENGTH characters"
            }
            val homepage = json.optionalString("homepage")
            require(homepage.isEmpty() || Permissions.hostOf(homepage) != null) {
                "\"homepage\" must be an http or https address"
            }

            val triggerArray = json.getJSONArray("triggers")
            require(triggerArray.length() > 0) { "At least one trigger is needed" }
            val triggers = List(triggerArray.length()) { trigger(triggerArray.getJSONObject(it)) }.distinct()

            val conditions =
                if (json.has("conditions")) ConditionJson.decode(json.getJSONObject("conditions")).cleaned() else NO_CONDITIONS

            val settings = if (json.has("settings")) Setting.listFromJson(json.getJSONArray("settings")) else emptyList()
            val permissions =
                if (json.has("permissions")) Permissions.fromJson(json.getJSONObject("permissions")) else Permissions()
            val urlKeys = settings.filter { it.type == SettingType.URL }.map { it.key }.toSet()
            val needed = permissionsNeededBy(triggers, conditions)
            require(Permission.READ_NOTIFICATIONS !in needed || Permission.READ_NOTIFICATIONS in permissions) {
                "The notification trigger needs the \"readNotifications\" permission"
            }
            require(Permission.SMS !in needed || Permission.SMS in permissions) {
                "The text message trigger needs the \"readSms\" permission"
            }
            require(Permission.CALENDAR !in needed || Permission.CALENDAR in permissions) {
                "Calendar triggers and conditions need the \"readCalendar\" permission"
            }
            val badKeys = permissions.settingKeys - urlKeys
            require(badKeys.isEmpty()) {
                "The network permission refers to ${badKeys.joinToString()}, which isn't a setting of type \"url\""
            }

            val main = if (json.has("main")) json.requireString("main") else "main.js"
            require(SCRIPT_NAME.matches(main)) { "\"main\" must name a .js file at the top level" }
            val script = requireNotNull(files[main]) { "The script $main is missing" }

            // Kept by path for linked(); they count as unused until it finds them imported
            val modules = files.keys
                .filter { it != main && MODULE_PATH.matches(it) && it.split('/').none { part -> part == "." || part == ".." } }
                .associateWith { files.getValue(it).textOrNull() }
            val knownFiles = setOf(MANIFEST, main, "README.md", "LICENSE", "icon.png")
            return AutomatonPackage(
                name = name,
                info = PluginInfo(
                    id, version,
                    description = json.optionalString("description"),
                    author = json.optionalString("author"),
                    license = json.optionalString("license"),
                    homepage = homepage,
                    summary = summary
                ),
                triggers = triggers,
                putBack = json.has("putBack") && json.requireBoolean("putBack"),
                conditions = conditions,
                permissions = permissions,
                settings = settings,
                script = script.decode(main),
                readme = files["README.md"]?.decode("README.md"),
                licenseText = files["LICENSE"]?.decode("LICENSE"),
                icon = files["icon.png"],
                warnings = json.keys().asSequence().filter { it !in FIELDS }.map { "Unknown manifest field: $it" }.toList() +
                    files.keys.filter { it !in knownFiles }.map { "Unused file: $it" },
                modules = modules,
                main = main
            )
        }

        internal fun triggerJson(trigger: Trigger): JSONObject = when (trigger) {
            is Trigger.Manual -> JSONObject().put("type", "manual")
            is Trigger.Share -> JSONObject().put("type", "share")
            is Trigger.NetworkChange -> JSONObject().put("type", "network")
            // Without the name, which can reveal where the user lives
            is Trigger.Wifi -> JSONObject().put("type", "wifi").put("connected", trigger.connected)
            is Trigger.DailyTime ->
                JSONObject().put("type", "dailyTime").put("hour", trigger.hour).put("minute", trigger.minute)
                    .apply {
                        if (trigger.exact) put("exact", true)
                        trigger.until?.let { put("until", "%02d:%02d".format(Locale.ROOT, it / 60, it % 60)) }
                    }
            is Trigger.Interval -> JSONObject().put("type", "interval").put("minutes", trigger.minutes)
            // Without the location, which is where the user lives
            is Trigger.Sun -> JSONObject().put("type", "sun").put("event", trigger.event.name.lowercase(Locale.ROOT))
                .apply {
                    if (trigger.offset != 0) put("offset", trigger.offset)
                    trigger.untilOffset?.let { put("untilOffset", it) }
                }
            is Trigger.PhoneStart -> JSONObject().put("type", "start")
            is Trigger.BatteryLevel -> JSONObject().put("type", "battery")
                .put("condition", trigger.condition.label)
                .put("threshold", trigger.threshold)
            is Trigger.Charger -> JSONObject().put("type", "charger").put("connected", trigger.connected)
                .apply { if (trigger.source != PlugType.ANY) put("source", trigger.source.key) }
            is Trigger.Screen -> JSONObject().put("type", "screen").put("state", trigger.state.name.lowercase(Locale.ROOT))
            is Trigger.UsbDevice -> JSONObject().put("type", "usb").put("connected", trigger.connected)
            is Trigger.Vpn -> JSONObject().put("type", "vpn").put("connected", trigger.connected)
            is Trigger.Headphones -> JSONObject().put("type", "headphones").put("connected", trigger.connected)
            // Without the device, which means nothing on another phone
            is Trigger.Bluetooth -> JSONObject().put("type", "bluetooth").put("connected", trigger.connected)
            is Trigger.Nfc -> JSONObject().put("type", "nfc")
            // Without the words, which can be the name of someone the user knows
            is Trigger.AppNotification -> JSONObject().put("type", "notification")
                .apply { if (trigger.app.isNotEmpty()) put("app", trigger.app) }
            // Without the sender and words, which can be someone the user knows
            is Trigger.TextMessage -> JSONObject().put("type", "sms").apply { if (trigger.any) put("any", true) }
            // Without the calendar and words, which say what the user's events are
            is Trigger.CalendarEvent -> JSONObject().put("type", "calendar")
                .put("on", if (trigger.atStart) "start" else "end")
                .apply { if (trigger.offset != 0) put("minutes", trigger.offset) }
        }

        /** "HH:mm" as minutes past midnight. */
        private fun JSONObject.until(): Int {
            val match = requireNotNull(CLOCK.matchEntire(requireString("until"))) {
                "\"until\" must be a time such as 07:00"
            }
            val (hour, minute) = match.destructured
            return hour.toInt() * 60 + minute.toInt()
        }

        private fun trigger(json: JSONObject): Trigger = when (val type = json.requireString("type")) {
            "manual" -> Trigger.Manual
            "share" -> Trigger.Share
            "network" -> Trigger.NetworkChange
            "wifi" -> Trigger.Wifi(json.optionalSsid(), json.requireBoolean("connected"))
            "dailyTime" -> Trigger.DailyTime(
                json.requireInt("hour", 0..23), json.requireInt("minute", 0..59),
                exact = json.has("exact") && json.requireBoolean("exact"),
                until = if (json.has("until")) json.until() else null
            )
            "interval" -> Trigger.Interval(json.requireInt("minutes"))
            "start" -> Trigger.PhoneStart
            "sun" -> {
                val event = json.requireString("event")
                val max = Trigger.Sun.MAX_OFFSET
                Trigger.Sun(
                    requireNotNull(SunEvent.entries.firstOrNull { it.name.lowercase(Locale.ROOT) == event }) {
                        "Unknown sun event: $event. Use sunrise or sunset"
                    },
                    if (json.has("offset")) json.requireInt("offset", -max..max) else 0,
                    latitude = null, longitude = null,
                    untilOffset = if (json.has("untilOffset")) json.requireInt("untilOffset", -max..max) else null
                )
            }
            "battery" ->
                Trigger.BatteryLevel(json.requireInt("threshold", 1..99), json.requireBatteryCondition())
            "charger" -> {
                val source = if (json.has("source")) json.requireString("source") else PlugType.ANY.key
                Trigger.Charger(
                    json.requireBoolean("connected"),
                    requireNotNull(PlugType.entries.firstOrNull { it.key == source }) {
                        "Unknown power source: $source. Use any, ac, usb, wireless or dock"
                    }
                )
            }
            "screen" -> {
                val state = json.requireString("state")
                Trigger.Screen(requireNotNull(ScreenState.entries.firstOrNull { it.name.lowercase(Locale.ROOT) == state }) {
                    "Unknown screen state: $state. Use on, off or unlocked"
                })
            }
            "usb" -> Trigger.UsbDevice(json.requireBoolean("connected"))
            "vpn" -> Trigger.Vpn(json.requireBoolean("connected"))
            "headphones" -> Trigger.Headphones(json.requireBoolean("connected"))
            "bluetooth" -> Trigger.Bluetooth("", "", json.requireBoolean("connected"))
            "nfc" -> Trigger.Nfc("", "")
            "notification" -> Trigger.AppNotification(json.optionalString("app"), json.optionalString("words"))
            "sms" -> Trigger.TextMessage(
                json.optionalString("from"), json.optionalString("words"),
                any = json.has("any") && json.requireBoolean("any")
            )
            "calendar" -> Trigger.CalendarEvent(
                atStart = when (val on = json.requireString("on")) {
                    "start" -> true
                    "end" -> false
                    else -> throw IllegalArgumentException("\"on\" must be \"start\" or \"end\", not $on")
                },
                offset = if (json.has("minutes")) json.requireInt("minutes", 0..Trigger.CalendarEvent.MAX_OFFSET) else 0,
                calendar = json.optionalString("calendar"),
                account = json.optionalString("account"),
                words = json.optionalString("words")
            )
            else -> throw IllegalArgumentException("Unknown trigger type: $type")
        }

        private fun JSONObject.optionalString(key: String) = if (has(key)) requireString(key).trim() else ""
    }
}
