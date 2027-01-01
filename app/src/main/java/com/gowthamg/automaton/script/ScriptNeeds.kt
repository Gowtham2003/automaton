package com.gowthamg.automaton.script

import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions

/** The permissions [script] seems to need, as a starting point for the author. Its triggers can need more. */
fun suggestPermissions(script: String) = Permissions(
    network = Regex("https?://[A-Za-z0-9._-]+").findAll(script).mapNotNull { match ->
        Permissions.hostOf(match.value)?.let { if (match.value.startsWith("http://")) "http://$it" else it }
    }.toSet(),
    granted = SCRIPT_FUNCTIONS.filter { script.calls(it.name) }
        .mapNotNull { (it.gate as? Gate.Needs)?.permission }.toSet() +
        // A link in a notification needs it too
        listOfNotNull(Permission.OPEN.takeIf { script.calls("notify.show") && URL_OPTION.containsMatchIn(script) })
)

// As "url: link" or the shorthand "{ url }"
private val URL_OPTION = Regex("\\burl\\s*:|[{,]\\s*url\\s*[,}]")

/** Whether a script calls any of these [functions], as far as can be told without running it. */
internal fun String.calls(vararg functions: String) =
    Regex("\\b(${functions.joinToString("|") { Regex.escape(it) }})\\s*\\(").containsMatchIn(this)
