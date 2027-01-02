package com.gowthamg.automaton.model

import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** What powers the phone. [ANY] is also how a kind of power Android doesn't name is read. */
enum class PlugType(
    /** Starts [Trigger.Charger]'s name, which scripts see. */
    val label: String
) {
    ANY("Charger"), AC("Wall charger"), USB("USB power"), WIRELESS("Wireless charger"), DOCK("Dock");

    /** In packages and in the script's `atm.context.trigger`. */
    val key get() = name.lowercase(Locale.ROOT)
}

sealed class Trigger {
    /** The script's `atm.context.trigger.label`, so changing it can break scripts. */
    abstract val displayName: String
    abstract val typeName: String

    /** Only runs when the user starts it, which works for every automation; this is for those with nothing else. */
    object Manual : Trigger() {
        override val displayName = "manual"
        override val typeName    = "Manual"
    }

    /** The user shares text to Automaton from another app and chooses the automation. */
    object Share : Trigger() {
        override val displayName = "share"
        override val typeName    = "Shared to Automaton"
    }

    object NetworkChange : Trigger() {
        override val displayName = "Network Change"
        override val typeName    = "Network change"
    }

    /** An empty [ssid] means any Wi-Fi network, which works without location access. */
    data class Wifi(val ssid: String, val connected: Boolean) : Trigger() {
        val network get() = ssid.ifEmpty { "Wi-Fi" }
        override val displayName = if (connected) "Connected to $network" else "Disconnected from $network"
        override val typeName    = "Wi-Fi network"
    }

    /**
     * Some phones deliver ordinary exact alarms minutes late. [exact] uses the kind alarm clocks do,
     * which Android shows to the user as their next alarm.
     */
    data class DailyTime(
        val hour: Int, val minute: Int, val exact: Boolean = false,
        /** When it ends, in minutes past midnight, for a routine that puts things back. */
        val until: Int? = null
    ) : Trigger() {
        override val displayName = "%02d:%02d daily".format(hour, minute)
        override val typeName    = "Time of day"
    }

    /**
     * At sunrise or sunset at a place, [offset] minutes later, or earlier if negative. Without a [latitude]
     * and [longitude], as in a new plugin, it never fires.
     */
    data class Sun(
        val event: SunEvent, val offset: Int, val latitude: Double?, val longitude: Double?,
        /** As [offset], from the other sun event, which ends it for a routine that puts things back. */
        val untilOffset: Int? = null
    ) : Trigger() {
        val hasLocation get() = latitude != null && longitude != null

        private val moment = event.name.lowercase(Locale.ROOT)

        /** For example "30 minutes before sunset". */
        val time = when {
            offset == 0 -> moment
            else -> "${abs(offset).let { if (it == 1) "1 minute" else "$it minutes" }} " +
                "${if (offset < 0) "before" else "after"} $moment"
        }
        override val displayName = time.replaceFirstChar { it.uppercase() }
        override val typeName    = "Sunrise or sunset"

        /** To about a kilometre, which is plenty for the sun and says less about where the user lives. */
        fun rounded() = copy(latitude = latitude?.roundedToCents(), longitude = longitude?.roundedToCents())

        private fun Double.roundedToCents() = Math.round(this * 100) / 100.0

        companion object {
            const val MAX_OFFSET = 720
        }
    }

    /** Runs at fixed clock times counted from midnight, such as :00 and :30, not from when it was turned on. */
    data class Interval(val minutes: Int) : Trigger() {
        init {
            require(minutes in INTERVALS) { "\"minutes\" must be one of ${INTERVALS.joinToString()}" }
        }

        override val displayName = when {
            minutes < 60 -> "Every $minutes minutes"
            minutes == 60 -> "Every hour"
            else -> "Every ${minutes / 60} hours"
        }
        override val typeName    = "Repeat"
    }

    /** After the phone was turned on or restarted and unlocked for the first time, since nothing can be read before. */
    object PhoneStart : Trigger() {
        override val displayName = "start"
        override val typeName    = "Phone starts"
    }

    data class BatteryLevel(val threshold: Int, val condition: BatteryCondition) : Trigger() {
        override val displayName = "Battery ${condition.label} $threshold%"
        override val typeName    = "Battery level"
    }

    data class Charger(val connected: Boolean, val source: PlugType = PlugType.ANY) : Trigger() {
        override val displayName = "${source.label} ${if (connected) "connected" else "disconnected"}"
        override val typeName    = "Charger"
    }

    /** Any VPN, as Android doesn't say which app it belongs to. */
    data class Vpn(val connected: Boolean) : Trigger() {
        override val displayName = if (connected) "VPN connected" else "VPN disconnected"
        override val typeName    = "VPN"
    }

    /** Any accessory plugged into the phone's USB port. Android doesn't report plain keyboards and mice. */
    data class UsbDevice(val connected: Boolean) : Trigger() {
        override val displayName = if (connected) "USB device connected" else "USB device disconnected"
        override val typeName    = "USB device"
    }

    data class Screen(val state: ScreenState) : Trigger() {
        override val displayName = when (state) {
            ScreenState.ON -> "Screen on"
            ScreenState.OFF -> "Screen off"
            ScreenState.UNLOCKED -> "Phone unlocked"
        }
        override val typeName    = "Screen"
    }

    /** Wired, USB or Bluetooth. Android can't tell Bluetooth headphones from a speaker or a car. */
    data class Headphones(val connected: Boolean) : Trigger() {
        override val displayName = if (connected) "Headphones connected" else "Headphones disconnected"
        override val typeName    = "Headphones"
    }

    /** An empty [address] means any device. [name] is only for showing. */
    data class Bluetooth(val address: String, val name: String, val connected: Boolean) : Trigger() {
        val device get() = name.ifEmpty { "a Bluetooth device" }
        override val displayName = if (connected) "Connected to $device" else "Disconnected from $device"
        override val typeName    = "Bluetooth device"

        fun isFor(address: String, connected: Boolean) =
            this.connected == connected && (this.address.isEmpty() || this.address == address)
    }

    /** An empty [tagId], as in a new plugin, never fires: the user has to scan a tag first. [name] is only for showing. */
    data class Nfc(val tagId: String, val name: String) : Trigger() {
        override val displayName = "nfc"
        override val typeName    = "NFC tag"
    }

    /**
     * Another app shows a notification. [app] is a package name, empty for any app, and [words] have to be
     * in it, empty for any. With neither, as in a new plugin, it never fires: it would run all the time.
     */
    data class AppNotification(val app: String, val words: String) : Trigger() {
        override val displayName = "notification"
        override val typeName    = "Notification"

        val isChosen get() = app.isNotEmpty() || words.isNotBlank()

        fun isFor(shown: ShownNotification) = isChosen && (app.isEmpty() || app == shown.app) &&
            "${shown.title}\n${shown.text}".contains(words.trim(), ignoreCase = true)
    }

    /**
     * A text message arrives. [from] is a number or a sender's name and [words] have to be in the text, each empty
     * for any. It runs on every message only with [any]: empty filters alone, as in a new plugin, never fire.
     */
    data class TextMessage(val from: String = "", val words: String = "", val any: Boolean = false) : Trigger() {
        override val displayName = "text message"
        override val typeName    = "Text message"

        val isChosen get() = any || from.isNotBlank() || words.isNotBlank()

        fun isFor(message: TextReceived) = any || isChosen &&
            (from.isBlank() || isSender(from.trim(), message.sender)) &&
            message.text.contains(words.trim(), ignoreCase = true)
    }

    /**
     * A calendar event starts, [offset] minutes early, or ends, [offset] minutes late. An empty [calendar]
     * means any, and [words] have to be in the title, empty for any. A calendar is kept by its name and
     * [account], since its ID differs from phone to phone.
     */
    data class CalendarEvent(
        val atStart: Boolean = true,
        val offset: Int = 0,
        val calendar: String = "",
        val account: String = "",
        val words: String = ""
    ) : Trigger() {
        override val displayName = "calendar"
        override val typeName    = "Calendar event"

        companion object {
            const val MAX_OFFSET = 30
        }
    }
}

private val TYPED_NUMBER = Regex("[0-9 +()-]+")

/** Numbers shorter than this are short codes, which have to be the whole sender. */
private const val FULL_NUMBER_DIGITS = 7

/**
 * Whether [sender] is the one typed as [from]. A number is compared by its digits, without the zero some put in
 * front, so that spaces and a country code on either side don't matter. A short code has to be the same. Anything
 * else only has to be part of the sender's name.
 */
private fun isSender(from: String, sender: String): Boolean {
    if (!TYPED_NUMBER.matches(from)) return sender.contains(from, ignoreCase = true)
    val typed = from.filter { it.isDigit() }
    val digits = sender.filter { it.isDigit() }
    val wanted = typed.trimStart('0')
    val sent = digits.trimStart('0')
    return when {
        wanted.isEmpty() -> false
        wanted.length < FULL_NUMBER_DIGITS || sent.length < FULL_NUMBER_DIGITS -> digits == typed
        else -> sent.endsWith(wanted) || wanted.endsWith(sent)
    }
}

enum class BatteryCondition(val label: String) {
    BELOW("below"),
    ABOVE("above")
}

enum class ScreenState { ON, OFF, UNLOCKED }

enum class SunEvent { SUNRISE, SUNSET }

fun Trigger.BatteryLevel.isMet(level: Int): Boolean = when (condition) {
    BatteryCondition.BELOW -> level < threshold
    BatteryCondition.ABOVE -> level > threshold
}

/** Stands for the name of a Wi-Fi network that Android doesn't let us see. */
const val UNREADABLE_SSID = ""

/** The Quick Settings tiles there are; see [Automation.tileSlot]. */
val TILE_SLOTS = 1..5

/** In minutes. Each divides a day evenly, so the clock times are the same every day. Declare before [TRIGGER_TYPES]. */
val INTERVALS = listOf(15, 30, 60, 120, 180, 240, 360, 480, 720)

/** Display-ordered list of one representative per trigger type, used by the type picker. */
val TRIGGER_TYPES: List<Trigger> = listOf(
    Trigger.Manual,
    Trigger.Share,
    Trigger.NetworkChange,
    Trigger.Wifi("", connected = true),
    Trigger.DailyTime(8, 0),
    Trigger.Sun(SunEvent.SUNSET, 0, null, null),
    Trigger.CalendarEvent(),
    Trigger.Interval(60),
    Trigger.PhoneStart,
    Trigger.BatteryLevel(20, BatteryCondition.BELOW),
    Trigger.Charger(connected = true),
    Trigger.Screen(ScreenState.ON),
    Trigger.Headphones(connected = true),
    Trigger.Vpn(connected = true),
    Trigger.UsbDevice(connected = true),
    Trigger.Bluetooth("", "", connected = true),
    Trigger.Nfc("", ""),
    Trigger.AppNotification("", ""),
    Trigger.TextMessage()
)

data class Automation(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    /** The script runs when any of these fires. */
    val triggers: List<Trigger>,
    val script: String,
    val enabled: Boolean = true,
    /** Null for automations written in the app, which aren't restricted. Keep it when the script is edited. */
    val permissions: Permissions? = null,
    val settings: List<Setting> = emptyList(),
    /** What the user entered, by setting key. Secrets are encrypted with [SecretBox]. */
    val settingValues: Map<String, Any> = emptyMap(),
    /** Null for automations written in the app and for edited copies of a plugin. */
    val plugin: PluginInfo? = null,
    /** How the user last exported this automation, so that the next version gets the same ID. */
    val exportedAs: PluginInfo? = null,
    /** The Quick Settings tile that runs this, from [TILE_SLOTS], or null. No two automations share one. */
    val tileSlot: Int? = null,
    /** Checked when a trigger fires, but not when the user starts it. */
    val conditions: Condition.Group = NO_CONDITIONS,
    /** What [script] was made from, or null if it was written as code. Set both together, with [toScript]. */
    val actions: List<Action>? = null,
    /** Lets a restricted script open apps and links in the background, see [opensOnlyByTap]. */
    val opensWithoutTap: Boolean = false,
    /** Whether what a run changes goes back to how it was when its trigger ends, see [hasEnd]. */
    val putBack: Boolean = false
) {
    /** Whether it can be chosen for text shared to Automaton. */
    val takesShares get() = enabled && Trigger.Share in triggers

    /** The trigger for this tag, if a tap should run the automation. */
    fun nfcTrigger(tagId: String): Trigger.Nfc? = triggers.filterIsInstance<Trigger.Nfc>()
        .firstOrNull { enabled && tagId.isNotEmpty() && it.tagId == tagId }

    /** Needs [Access.READ_NOTIFICATIONS]. */
    val readsNotifications get() = triggers.any { it is Trigger.AppNotification && it.isChosen }

    /** Needs [Access.SMS]. */
    val readsTexts get() = triggers.any { it is Trigger.TextMessage && it.isChosen }

    val usesCalendar
        get() = triggers.any { it is Trigger.CalendarEvent } ||
            conditions.flatten().any { it is Condition.CalendarEvent }

    val usesWifi get() = triggers.any { it is Trigger.Wifi } || conditions.flatten().any { it is Condition.Wifi }

    /** Needs [Access.WIFI_NAMES]. */
    val usesWifiNames
        get() = triggers.any { it is Trigger.Wifi && it.ssid.isNotEmpty() } ||
            conditions.flatten().any { it is Condition.Wifi && it.ssid.isNotEmpty() }

    init {
        require(plugin == null || permissions != null) { "A plugin must have permissions" }
    }
}

/** What to say when a tapped tag runs nothing. */
fun List<Automation>.idleTagMessage(tagId: String): String {
    // Only routines that are off can have the tag and not run for it
    val off = filter { a -> a.triggers.any { it is Trigger.Nfc && it.tagId == tagId } }.map { it.name }
    if (off.isEmpty()) return "No routine uses this NFC tag"
    return "${off.joinToString(" and ")} ${if (off.size == 1) "is" else "are"} turned off"
}

/** A copy for the user to change: off, no longer the plugin or what was exported, and without the tile. */
fun Automation.duplicated(): Automation = copy(
    id = UUID.randomUUID().toString(),
    name = "$name (copy)",
    enabled = false,
    // Permissions are kept, so the copy of a plugin stays restricted
    plugin = null,
    exportedAs = null,
    tileSlot = null
)
