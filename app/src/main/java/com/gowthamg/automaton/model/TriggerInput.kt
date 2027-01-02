package com.gowthamg.automaton.model

import com.gowthamg.automaton.ui.common.appName
import org.json.JSONObject

/** What another app's notification says. */
data class ShownNotification(
    /** Package name. */
    val app: String,
    val title: String,
    val text: String,
    /** When the message in it was sent, or 0 if it isn't a chat. Tells the same words sent twice apart. */
    val sentAt: Long = 0
)

/** A text message, joined if it came in parts. Either field can be empty. */
data class TextReceived(val sender: String, val text: String)

/** Joins the sender and body of each part of one message, or null if there are none. */
fun joinParts(parts: List<Pair<String?, String?>>): TextReceived? {
    if (parts.isEmpty()) return null
    return TextReceived(parts.first().first.orEmpty(), parts.joinToString("") { it.second.orEmpty() })
}

/** The trigger's `type` in scripts and packages. */
val Trigger.scriptType: String
    get() = when (this) {
        is Trigger.Manual -> "manual"
        is Trigger.Share -> "share"
        is Trigger.NetworkChange -> "network"
        is Trigger.Wifi -> "wifi"
        is Trigger.DailyTime -> "dailyTime"
        is Trigger.Sun -> "sun"
        is Trigger.Interval -> "interval"
        is Trigger.PhoneStart -> "start"
        is Trigger.BatteryLevel -> "battery"
        is Trigger.Charger -> "charger"
        is Trigger.Vpn -> "vpn"
        is Trigger.UsbDevice -> "usb"
        is Trigger.Screen -> "screen"
        is Trigger.Headphones -> "headphones"
        is Trigger.Bluetooth -> "bluetooth"
        is Trigger.Nfc -> "nfc"
        is Trigger.AppNotification -> "notification"
        is Trigger.CalendarEvent -> "calendar"
        is Trigger.TextMessage -> "sms"
    }

/**
 * `atm.context.trigger`: what every run is told, with the [data] of its trigger. What has no value is left out,
 * apart from shared text, which a script can count on.
 */
fun triggerInput(type: String, label: String, time: Long, scheduledAt: Long?, data: JSONObject): JSONObject {
    val input = JSONObject().put("type", type).put("label", label).put("time", time)
        .putOpt("scheduledTime", scheduledAt)
    data.keys().forEach { key ->
        val value = data.get(key)
        if (value != "" || type == "share" && key == "text") input.put(key, value)
    }
    return input
}

/**
 * What `atm.context.trigger` has of a notification from the app called [appName]. An imported script only sees what
 * it says with the permission for that, since the user can add this trigger to any plugin.
 */
fun notificationData(shown: ShownNotification, appName: String, permissions: Permissions?): JSONObject =
    if (permissions != null && Permission.READ_NOTIFICATIONS !in permissions) JSONObject() else JSONObject()
        .put("appName", appName)
        .put("packageName", shown.app)
        .put("title", shown.title)
        .put("text", shown.text)

/** What `atm.context.trigger` has of a text message. As for notifications, a restricted script needs permission. */
fun textData(message: TextReceived, permissions: Permissions?): JSONObject =
    if (permissions != null && Permission.SMS !in permissions) JSONObject() else JSONObject()
        .put("sender", message.sender)
        .put("text", message.text)

private val LINK = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)

/** The first web address in [text] without the punctuation after it, or "". Apps often share a link inside a sentence. */
fun firstLink(text: String): String {
    var link = LINK.find(text)?.value ?: return ""
    while (link.last() in ".,;:!?'" || link.last() == ')' && link.count { it == ')' } > link.count { it == '(' }) {
        link = link.dropLast(1)
    }
    return link
}

/** What `atm.context.trigger` has of text shared to Automaton. */
fun sharedData(text: String, title: String): JSONObject = JSONObject()
    .put("text", text)
    .put("url", firstLink(text))
    .put("title", title)
