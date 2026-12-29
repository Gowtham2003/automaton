package com.gowthamg.automaton

/** What [newer] allows that this doesn't. */
fun Permissions.addedIn(newer: Permissions) = Permissions(
    network = newer.network - network,
    notify = newer.notify && !notify,
    deviceInfo = newer.deviceInfo && !deviceInfo,
    sound = newer.sound && !sound,
    open = newer.open && !open,
    clipboard = newer.clipboard && !clipboard,
    readNotifications = newer.readNotifications && !readNotifications,
    nowPlaying = newer.nowPlaying && !nowPlaying,
    display = newer.display && !display
)

/** What updating to [newer] would allow that this plugin can't do now. */
fun Automation.newPermissions(newer: AutomatonPackage): Permissions {
    val old = permissions ?: Permissions()
    val added = old.addedIn(newer.permissions)
    // A new default can point a setting that was already allowed at another server
    val before = old.resolve(effectiveSettings { it }).network
    val kept = newer.permissions.copy(network = newer.permissions.network intersect old.network)
    val moved = kept.resolve(withPackage(newer).effectiveSettings { it }).network
        .filter { it !in before && "http://$it" !in before }
    return added.copy(network = added.network + moved)
}

/** The script, permissions and settings of [newer], with the values the user entered that still apply. */
private fun Automation.withPackage(newer: AutomatonPackage): Automation {
    val oldTypes = settings.associate { it.key to it.type }
    return copy(
        script = newer.script,
        permissions = newer.permissions,
        settings = newer.settings,
        // A key that changed type must not keep its value: an encrypted secret could end up as text
        settingValues = settingValues.filterKeys { key ->
            newer.settings.any { it.key == key && it.type == oldTypes[key] }
        }
    )
}

/**
 * This plugin updated to [newer], keeping the user's name, triggers and settings. It is turned off
 * if it asks for new permissions or has new settings to fill in.
 */
fun Automation.updatedTo(newer: AutomatonPackage): Automation {
    val current = requireNotNull(plugin) { "Only plugins can be updated" }
    require(current.id == newer.info.id) { "A different plugin" }
    val updated = withPackage(newer).copy(plugin = newer.info.copy(official = current.official))
    val asksForMore = newPermissions(newer) != Permissions()
    return updated.copy(enabled = enabled && !asksForMore && updated.missingSettings().isEmpty())
}

/** The permissions [script] seems to need, as a starting point for the author. Its triggers can need more. */
fun suggestPermissions(script: String) = Permissions(
    network = Regex("https?://[A-Za-z0-9._-]+").findAll(script).mapNotNull { match ->
        Permissions.hostOf(match.value)?.let { if (match.value.startsWith("http://")) "http://$it" else it }
    }.toSet(),
    notify = script.calls("notify", "ask", "askText"),
    deviceInfo = script.calls("getDeviceInfo"),
    sound = script.calls("alarm", "speak", "mediaControl", "setVolume", "setSoundMode", "setDoNotDisturb"),
    open = script.calls("openUrl", "openApp"),
    clipboard = script.calls("copyText"),
    nowPlaying = script.calls("getNowPlaying"),
    display = script.calls("setBrightness", "setScreenTimeout")
)

/** Whether a script calls any of these [functions], as far as can be told without running it. */
internal fun String.calls(vararg functions: String) =
    Regex("\\b(${functions.joinToString("|")})\\s*\\(").containsMatchIn(this)

enum class Change { NONE, ADDED, REMOVED }

data class DiffLine(val text: String, val change: Change)

private const val MAX_DIFF_CELLS = 4_000_000

/** The lines of [new], with what was added to and removed from [old]. */
fun diffLines(old: String, new: String): List<DiffLine> {
    val before = old.lines()
    val after = new.lines()
    val same = before.zip(after).takeWhile { (a, b) -> a == b }.size
    val sameAtEnd = before.drop(same).asReversed().zip(after.drop(same).asReversed()).takeWhile { (a, b) -> a == b }.size
    val a = before.subList(same, before.size - sameAtEnd)
    val b = after.subList(same, after.size - sameAtEnd)

    return buildList {
        before.take(same).forEach { add(DiffLine(it, Change.NONE)) }
        if (a.size.toLong() * b.size > MAX_DIFF_CELLS) {
            // Comparing scripts this different would take too much memory
            a.forEach { add(DiffLine(it, Change.REMOVED)) }
            b.forEach { add(DiffLine(it, Change.ADDED)) }
        } else {
            // common[i][j]: the most lines a from i and b from j have in common, in order
            val common = Array(a.size + 1) { IntArray(b.size + 1) }
            for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
                common[i][j] = if (a[i] == b[j]) common[i + 1][j + 1] + 1 else maxOf(common[i + 1][j], common[i][j + 1])
            }
            var i = 0
            var j = 0
            while (i < a.size || j < b.size) {
                when {
                    i < a.size && j < b.size && a[i] == b[j] -> { add(DiffLine(a[i], Change.NONE)); i++; j++ }
                    j == b.size || (i < a.size && common[i + 1][j] >= common[i][j + 1]) ->
                        add(DiffLine(a[i++], Change.REMOVED))
                    else -> add(DiffLine(b[j++], Change.ADDED))
                }
            }
        }
        before.takeLast(sameAtEnd).forEach { add(DiffLine(it, Change.NONE)) }
    }
}
