package com.gowthamg.automaton.model

/** These reach files or parts of apps that a link in a browser can't. */
private val BLOCKED_SCHEMES = setOf("file", "content", "intent", "android-app", "javascript", "data")

/**
 * The scheme of an address to open, which can also be an app's own kind of link, such as `geo:` or `spotify:`.
 * [function] is who the refusal is from.
 */
fun linkScheme(url: String, function: String = "apps.openUrl"): String {
    val scheme = Regex("([A-Za-z][A-Za-z0-9+.-]*):.+").matchEntire(url.trim())?.groupValues?.get(1)?.lowercase()
    requireNotNull(scheme) { "$function() needs a full address, such as https://example.com" }
    require(scheme !in BLOCKED_SCHEMES) { "$function() can't open $scheme: links" }
    return scheme
}
