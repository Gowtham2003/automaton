package com.gowthamg.automaton

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/** Something that must be true when a trigger fires, or the automation doesn't run. */
sealed class Condition {

    /** In minutes after midnight, without [to] itself. May pass midnight; the same time twice means all day. */
    data class TimeRange(val from: Int, val to: Int) : Condition()

    /** Days of the week as in [Calendar.DAY_OF_WEEK]. */
    data class Days(val days: Set<Int>) : Condition()

    data class Charger(val connected: Boolean) : Condition()

    data class Screen(val on: Boolean) : Condition()

    data class Battery(val threshold: Int, val condition: BatteryCondition) : Condition()

    /** An empty [ssid] means any Wi-Fi network, which works without location access. */
    data class Wifi(val ssid: String, val connected: Boolean) : Condition()

    /** Whether the internet can be reached, not only whether a network is joined. */
    data class Internet(val connected: Boolean) : Condition()

    /** Met if [any] or else all of [conditions] are. An empty one is always met. */
    data class Group(val any: Boolean = false, val conditions: List<Condition> = emptyList()) : Condition()
}

val NO_CONDITIONS = Condition.Group()

/** How many groups can be inside each other, counting the outermost. */
const val MAX_GROUP_DEPTH = 3

/** What conditions are checked against. */
data class Situation(
    val minuteOfDay: Int,
    val dayOfWeek: Int,
    val isPluggedIn: Boolean,
    val batteryLevel: Int,
    /** The network's name, null for no Wi-Fi, or [WifiTracker.UNREADABLE]. */
    val wifi: String?,
    val isScreenOn: Boolean,
    val isOnline: Boolean
) {
    companion object {
        fun at(
            nowMs: Long, isPluggedIn: Boolean, batteryLevel: Int, wifi: String?, isScreenOn: Boolean,
            isOnline: Boolean, zone: TimeZone = TimeZone.getDefault()
        ): Situation {
            val now = Calendar.getInstance(zone).apply { timeInMillis = nowMs }
            return Situation(
                now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE), now.get(Calendar.DAY_OF_WEEK),
                isPluggedIn, batteryLevel, wifi, isScreenOn, isOnline
            )
        }
    }
}

fun Condition.isMet(now: Situation): Boolean = when (this) {
    is Condition.TimeRange -> when {
        from < to -> now.minuteOfDay in from until to
        from > to -> now.minuteOfDay >= from || now.minuteOfDay < to
        else -> true
    }
    is Condition.Days -> now.dayOfWeek in days
    is Condition.Charger -> now.isPluggedIn == connected
    is Condition.Screen -> now.isScreenOn == on
    is Condition.Battery -> Trigger.BatteryLevel(threshold, condition).isMet(now.batteryLevel)
    is Condition.Wifi -> when {
        ssid.isEmpty() -> (now.wifi != null) == connected
        // It may or may not be this network, so don't claim either
        now.wifi == WifiTracker.UNREADABLE -> false
        else -> (now.wifi == ssid) == connected
    }
    is Condition.Internet -> now.isOnline == connected
    is Condition.Group -> conditions.isEmpty() ||
        if (any) conditions.any { it.isMet(now) } else conditions.all { it.isMet(now) }
}

/** Every condition that isn't a group, at any depth. */
fun Condition.Group.flatten(): List<Condition> =
    conditions.flatMap { if (it is Condition.Group) it.flatten() else listOf(it) }

/** Without empty groups and spaces around network names, which keyboards like to add. */
fun Condition.Group.cleaned(): Condition.Group = copy(
    conditions = conditions.mapNotNull {
        when (it) {
            is Condition.Group -> it.cleaned().takeIf { group -> group.conditions.isNotEmpty() }
            is Condition.Wifi -> it.copy(ssid = it.ssid.trim())
            else -> it
        }
    }
)

/** Without the names of networks, which can reveal where the user lives. */
fun Condition.Group.withoutNames(): Condition.Group = copy(
    conditions = conditions.map {
        when (it) {
            is Condition.Group -> it.withoutNames()
            is Condition.Wifi -> it.copy(ssid = "")
            else -> it
        }
    }
)

/** The form used in packages, described in docs/automation-format.md, and in saved automations. */
object ConditionJson {
    private val DAYS = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")

    fun encode(group: Condition.Group): JSONObject =
        JSONObject().put(if (group.any) "any" else "all", JSONArray(group.conditions.map { encodeOne(it) }))

    private fun encodeOne(condition: Condition): JSONObject = when (condition) {
        is Condition.Group -> encode(condition)
        is Condition.TimeRange ->
            JSONObject().put("type", "time").put("from", clock(condition.from)).put("to", clock(condition.to))
        is Condition.Days -> JSONObject().put("type", "days")
            .put("days", JSONArray(condition.days.sorted().map { DAYS[it - Calendar.SUNDAY] }))
        is Condition.Charger -> JSONObject().put("type", "charger").put("connected", condition.connected)
        is Condition.Screen -> JSONObject().put("type", "screen").put("on", condition.on)
        is Condition.Battery -> JSONObject().put("type", "battery")
            .put("condition", condition.condition.label)
            .put("threshold", condition.threshold)
        is Condition.Internet -> JSONObject().put("type", "internet").put("connected", condition.connected)
        is Condition.Wifi -> JSONObject().put("type", "wifi").put("connected", condition.connected)
            .apply { if (condition.ssid.isNotEmpty()) put("ssid", condition.ssid) }
    }

    /** Throws, naming the problem, on anything it doesn't understand. */
    fun decode(json: JSONObject, depth: Int = 1): Condition.Group {
        require(depth <= MAX_GROUP_DEPTH) { "Conditions can be nested at most $MAX_GROUP_DEPTH deep" }
        require(json.length() == 1 && (json.has("all") || json.has("any"))) {
            "A group of conditions needs either \"all\" or \"any\""
        }
        val any = json.has("any")
        val array = json.getJSONArray(if (any) "any" else "all")
        return Condition.Group(any, List(array.length()) { decodeOne(array.getJSONObject(it), depth) })
    }

    private fun decodeOne(json: JSONObject, depth: Int): Condition {
        if (!json.has("type")) return decode(json, depth + 1)
        return when (val type = json.requireString("type")) {
            "time" -> Condition.TimeRange(minutes(json.requireString("from")), minutes(json.requireString("to")))
            "days" -> {
                val names = json.getJSONArray("days").let { array -> List(array.length()) { array.get(it) } }
                require(names.isNotEmpty()) { "\"days\" must name at least one day" }
                Condition.Days(names.map { name ->
                    val index = DAYS.indexOf(name)
                    require(index >= 0) { "Unknown day: $name. Use ${DAYS.joinToString()}" }
                    index + Calendar.SUNDAY
                }.toSet())
            }
            "charger" -> Condition.Charger(json.requireBoolean("connected"))
            "screen" -> Condition.Screen(json.requireBoolean("on"))
            "internet" -> Condition.Internet(json.requireBoolean("connected"))
            "battery" ->
                Condition.Battery(json.requireInt("threshold", 1..99), json.requireBatteryCondition())
            "wifi" -> Condition.Wifi(json.optionalSsid(), json.requireBoolean("connected"))
            else -> throw IllegalArgumentException("Unknown condition type: $type")
        }
    }

    private fun clock(minutes: Int) = "%02d:%02d".format(java.util.Locale.ROOT, minutes / 60, minutes % 60)

    private fun minutes(clock: String): Int {
        val (hour, minute) = requireNotNull(Regex("([01]\\d|2[0-3]):([0-5]\\d)").matchEntire(clock)) {
            "\"$clock\" must be a 24-hour time such as 09:00"
        }.destructured
        return hour.toInt() * 60 + minute.toInt()
    }
}

// Checked reading of manifest fields, shared with AutomatonPackage. Android's own getters convert between types.

internal fun JSONObject.requireBoolean(key: String): Boolean =
    requireNotNull(opt(key) as? Boolean) { "\"$key\" must be true or false" }

/** Android's getInt accepts text and rounds fractions; this doesn't. */
internal fun JSONObject.requireInt(key: String, range: IntRange = 0..Int.MAX_VALUE): Int {
    require(has(key)) { "\"$key\" is missing" }
    val value = requireNotNull(get(key) as? Int) { "\"$key\" must be a whole number" }
    require(value in range) { "\"$key\" is out of range: $value" }
    return value
}

internal fun JSONObject.requireBatteryCondition(): BatteryCondition {
    val label = requireString("condition")
    return requireNotNull(BatteryCondition.entries.firstOrNull { it.label == label }) {
        "Unknown battery condition: $label"
    }
}

/** A network name, or "" if there is none. */
internal fun JSONObject.optionalSsid(): String {
    val ssid = if (has("ssid")) requireString("ssid").trim() else ""
    require(ssid.length <= 32 && ssid.none { it.isISOControl() }) {
        "\"ssid\" must be one line of at most 32 characters"
    }
    return ssid
}
