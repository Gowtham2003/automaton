package com.gowthamg.pulse

import org.json.JSONArray
import org.json.JSONObject
import java.net.URL

class PermissionDeniedException(message: String) : Exception(message)

/**
 * What an imported script may use; see docs/automation-format.md. Scripts written in the app
 * have no [Permissions] (null) and aren't restricted.
 */
data class Permissions(
    /** Lowercase hosts, `*.example.com` for subdomains, `*` for any host, or `setting:key` for the host in a setting. */
    val network: Set<String> = emptySet(),
    val notify: Boolean = false,
    val deviceInfo: Boolean = false
) {
    /** Settings whose host the script may use. */
    val settingKeys: Set<String>
        get() = network.filter { it.startsWith(SETTING) }.map { it.removePrefix(SETTING) }.toSet()

    /** Replaces `setting:key` entries with the hosts the user entered. Call before running a script. */
    fun resolve(settings: Map<String, Any>): Permissions = copy(
        network = network.filterNot { it.startsWith(SETTING) }.toSet() +
            settingKeys.mapNotNull { key -> (settings[key] as? String)?.let(::hostOf) }
    )

    fun requireNotify() {
        if (!notify) throw PermissionDeniedException("notify() needs the \"notify\" permission")
    }

    fun requireDeviceInfo() {
        if (!deviceInfo) throw PermissionDeniedException("getDeviceInfo() needs the \"deviceInfo\" permission")
    }

    fun requireHost(url: URL) {
        // The HTTP client parses the URL again and may read these differently from java.net.URL,
        // which would let a URL pass the check for one host and connect to another
        if (url.userInfo != null || '\\' in url.toString()) {
            throw PermissionDeniedException("URLs with a user name or backslash aren't allowed")
        }
        val host = url.host.lowercase()
        if (!allowsHost(host)) {
            throw PermissionDeniedException("fetch() to $host needs the \"network\" permission for that host")
        }
    }

    private fun allowsHost(host: String): Boolean {
        if (ANY_HOST in network) return true
        if (!HOST.matches(host)) return false
        return host in network || network.any { it.startsWith("*.") && host.endsWith(it.drop(1)) }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("network", JSONArray(network))
        .put("notify", notify)
        .put("deviceInfo", deviceInfo)

    companion object {
        const val ANY_HOST = "*"
        private const val SETTING = "setting:"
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
            val unknown = json.keys().asSequence().toSet() - setOf("network", "notify", "deviceInfo")
            require(unknown.isEmpty()) { "Unknown permission: ${unknown.joinToString()}" }
            return Permissions(
                network = if (json.has("network")) hosts(json.getJSONArray("network")) else emptySet(),
                notify = json.has("notify") && json.getBoolean("notify"),
                deviceInfo = json.has("deviceInfo") && json.getBoolean("deviceInfo")
            )
        }

        private fun hosts(array: JSONArray): Set<String> =
            (0 until array.length()).map { i ->
                val entry = array.getString(i)
                if (entry.startsWith(SETTING)) return@map entry
                val host = entry.lowercase()
                require(host == ANY_HOST || HOST.matches(host.removePrefix("*."))) {
                    "Invalid host in the network permission: $host"
                }
                host
            }.toSet()
    }
}
