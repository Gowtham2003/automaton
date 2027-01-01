package com.gowthamg.automaton.script

// The web's own APIs that the sandbox lacks. tools/web-apis makes the asset that adds them.

/** What the asset adds to a script's globals. WebApisTest checks that it adds these and nothing else. */
internal val WEB_API_NAMES = listOf("URL", "URLSearchParams", "atob", "btoa", "DOMException")

internal const val WEB_APIS_ASSET = "web-apis.js"

private val NAMED = Regex("""(?<![\w$])(${WEB_API_NAMES.joinToString("|")})(?![\w$])""")

/**
 * Whether [script] names one of them. Loading the asset takes a while, so a script that doesn't does without, and
 * one that only builds a name from pieces doesn't find it.
 */
internal fun usesWebApis(script: String): Boolean = NAMED.containsMatchIn(script)
