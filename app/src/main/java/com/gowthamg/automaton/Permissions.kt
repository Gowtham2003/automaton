package com.gowthamg.automaton

import org.json.JSONArray
import org.json.JSONObject
import java.net.URL

class PermissionDeniedException(message: String) : Exception(message)

/** A permission in plain words. */
data class PermissionSummary(val text: String, val isWarning: Boolean = false)

/**
 * What an imported script may use; see docs/automation-format.md. Scripts written in the app
 * have no [Permissions] (null) and aren't restricted.
 */
data class Permissions(
    /**
     * Lowercase hosts, `*.example.com` for subdomains, `*` for any host, or `setting:key` for the
     * host in a setting. Hosts are https only unless they start with `http://`, which allows both.
     */
    val network: Set<String> = emptySet(),
    val notify: Boolean = false,
    val deviceInfo: Boolean = false,
    /** Alarms, speech, controlling media, the volume and silencing the phone. */
    val sound: Boolean = false,
    /** Opening apps and links. A link can carry data to any website, whatever [network] says. */
    val open: Boolean = false,
    val clipboard: Boolean = false,
    /** What the notification that started the script says. */
    val readNotifications: Boolean = false,
    /** Which app is playing, and the title and artist. */
    val nowPlaying: Boolean = false,
    /** The screen's brightness and timeout. */
    val display: Boolean = false
) {
    /** Settings whose host the script may use. */
    val settingKeys: Set<String>
        get() = network.filter { it.startsWith(SETTING) }.map { it.removePrefix(SETTING) }.toSet()

    /**
     * Replaces `setting:key` entries with the hosts the user entered, allowing plain http only if
     * the address uses it. Call before running a script.
     */
    fun resolve(settings: Map<String, Any>): Permissions = copy(
        network = network.filterNot { it.startsWith(SETTING) }.toSet() +
            settingKeys.mapNotNull { key ->
                val address = settings[key] as? String ?: return@mapNotNull null
                hostOf(address)?.let { if (address.startsWith(HTTP, ignoreCase = true)) HTTP + it else it }
            }
    )

    /** [values] are what the user entered; a `setting:key` host without one is named after the default. */
    fun summarize(settings: List<Setting>, values: Map<String, Any> = emptyMap()): List<PermissionSummary> = buildList {
        network.forEach { entry ->
            var host = entry.removePrefix(HTTP)
            var plain = entry.startsWith(HTTP)
            var broad = host == ANY_HOST
            val target = when {
                entry.startsWith(SETTING) -> {
                    val key = entry.removePrefix(SETTING)
                    val setting = settings.firstOrNull { it.key == key }
                    val address = listOf(values[key], setting?.default)
                        .firstNotNullOfOrNull { value -> (value as? String)?.takeIf { hostOf(it) != null } }
                    val name = "the address in \"${setting?.label ?: key}\""
                    if (address == null) name else {
                        plain = address.startsWith(HTTP, ignoreCase = true)
                        host = hostOf(address).orEmpty()
                        "$host, $name"
                    }
                }
                broad -> "any website or server"
                host.startsWith("*.") -> {
                    val domain = host.drop(2)
                    broad = PUBLIC_SUFFIX.matches(domain)
                    if (broad) "any website ending in .$domain" else "any site under $domain"
                }
                else -> host
            }
            add(PermissionSummary(
                "Connect to $target" + if (plain) ", without encryption" else "",
                isWarning = plain || broad
            ))
        }
        if (notify) add(PermissionSummary("Show notifications"))
        if (deviceInfo) add(PermissionSummary("Read the battery level and network type"))
        if (sound) add(PermissionSummary("Ring an alarm, speak, control media, change the volume and silence the phone"))
        if (open) add(PermissionSummary("Open apps and any website", isWarning = true))
        if (clipboard) add(PermissionSummary("Replace the text you last copied"))
        if (display) add(PermissionSummary("Change the screen's brightness and how long it stays on"))
        val canSend = network.isNotEmpty() || open
        if (readNotifications) {
            add(PermissionSummary(
                "Read the notifications that start it" + if (canSend) ", and send them to the places above" else "",
                isWarning = true
            ))
        }
        if (nowPlaying) {
            add(PermissionSummary(
                "See what's playing" + if (canSend) ", and send it to the places above" else "",
                isWarning = true
            ))
        }
    }

    fun requireNotify(function: String) {
        if (!notify) throw PermissionDeniedException("$function() needs the \"notify\" permission")
    }

    fun requireDeviceInfo() {
        if (!deviceInfo) throw PermissionDeniedException("getDeviceInfo() needs the \"deviceInfo\" permission")
    }

    fun requireSound(function: String) {
        if (!sound) throw PermissionDeniedException("$function() needs the \"sound\" permission")
    }

    fun requireOpen(function: String) {
        if (!open) throw PermissionDeniedException("$function() needs the \"open\" permission")
    }

    fun requireClipboard() {
        if (!clipboard) throw PermissionDeniedException("copyText() needs the \"clipboard\" permission")
    }

    fun requireNowPlaying() {
        if (!nowPlaying) throw PermissionDeniedException("getNowPlaying() needs the \"nowPlaying\" permission")
    }

    fun requireDisplay(function: String) {
        if (!display) throw PermissionDeniedException("$function() needs the \"display\" permission")
    }

    /** No permission allows this: the other routine may not be restricted. */
    fun refuseRunRoutine() {
        throw PermissionDeniedException("runRoutine() isn't allowed in plugins")
    }

    fun requireHost(url: URL) {
        // The HTTP client parses the URL again and may read these differently from java.net.URL,
        // which would let a URL pass the check for one host and connect to another
        if (url.userInfo != null || '\\' in url.toString()) {
            throw PermissionDeniedException("URLs with a user name or backslash aren't allowed")
        }
        val host = url.host.lowercase()
        val secure = url.protocol == "https"
        val allowed = network.filter { secure || it.startsWith(HTTP) }.map { it.removePrefix(HTTP) }
        if (!matches(host, allowed)) {
            val entry = if (secure) host else HTTP + host
            throw PermissionDeniedException("fetch() to $entry needs \"$entry\" in the \"network\" permission")
        }
    }

    private fun matches(host: String, allowed: List<String>): Boolean {
        if (ANY_HOST in allowed) return true
        if (!HOST.matches(host)) return false
        return host in allowed || allowed.any { it.startsWith("*.") && host.endsWith(it.drop(1)) }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("network", JSONArray(network))
        .put("notify", notify)
        .put("deviceInfo", deviceInfo)
        .put("sound", sound)
        .put("open", open)
        .put("clipboard", clipboard)
        .put("readNotifications", readNotifications)
        .put("nowPlaying", nowPlaying)
        .put("display", display)

    companion object {
        const val ANY_HOST = "*"
        private const val SETTING = "setting:"
        private const val HTTP = "http://"
        /** Endings that anyone can register under, such as `com` and `co.uk`. A guess: there are many more. */
        private val PUBLIC_SUFFIX = Regex("[a-z0-9-]+|(ac|co|com|edu|gov|net|org)\\.[a-z]{2}")
        private val HOST = Regex("[a-z0-9_-]+(\\.[a-z0-9_-]+)*")

        /** The host of an http or https address, or null if it isn't one. Never returns a wildcard. */
        fun hostOf(address: String): String? {
            val url = runCatching { URL(address) }.getOrNull() ?: return null
            if (url.protocol != "http" && url.protocol != "https") return null
            if (url.userInfo != null || '\\' in address) return null
            return url.host.lowercase().takeIf { HOST.matches(it) }
        }

        /** Throws, naming the problem, on anything it doesn't understand. */
        fun fromJson(json: JSONObject): Permissions {
            val unknown = json.keys().asSequence().toSet() -
                setOf("network", "notify", "deviceInfo", "sound", "open", "clipboard", "readNotifications", "nowPlaying", "display")
            require(unknown.isEmpty()) { "Unknown permission: ${unknown.joinToString()}" }
            return Permissions(
                network = if (json.has("network")) hosts(json.getJSONArray("network")) else emptySet(),
                notify = json.flag("notify"),
                deviceInfo = json.flag("deviceInfo"),
                sound = json.flag("sound"),
                open = json.flag("open"),
                clipboard = json.flag("clipboard"),
                readNotifications = json.flag("readNotifications"),
                nowPlaying = json.flag("nowPlaying"),
                display = json.flag("display")
            )
        }

        private fun JSONObject.flag(key: String) = has(key) && getBoolean(key)

        private fun hosts(array: JSONArray): Set<String> =
            (0 until array.length()).map { i ->
                val entry = array.getString(i)
                if (entry.startsWith(SETTING)) return@map entry
                val lowercase = entry.lowercase()
                val host = lowercase.removePrefix(HTTP)
                require(host == ANY_HOST || HOST.matches(host.removePrefix("*."))) {
                    "Invalid host in the network permission: $entry"
                }
                lowercase
            }.toSet()
    }
}
