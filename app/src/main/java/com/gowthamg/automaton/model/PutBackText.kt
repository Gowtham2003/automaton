package com.gowthamg.automaton.model

import kotlin.math.abs

/** What a routine's page says while it holds settings that [starts] changed. [time] formats a time of day. */
fun putBackLine(starts: List<Trigger>, pending: Boolean, time: (hour: Int, minute: Int) -> String): String {
    if (pending) return "Couldn't put everything back yet"
    val end = starts.singleOrNull()?.endText(time) ?: "when none of its triggers applies any more"
    return "Will be put back $end"
}

private fun Trigger.endText(time: (Int, Int) -> String): String? = when (this) {
    is Trigger.Wifi -> when {
        connected -> if (ssid.isEmpty()) "when Wi-Fi disconnects" else "when you leave $ssid"
        else -> if (ssid.isEmpty()) "when Wi-Fi connects" else "when you're back on $ssid"
    }
    is Trigger.Bluetooth ->
        "when ${name.ifEmpty { "the Bluetooth device" }} ${if (connected) "disconnects" else "connects"}"
    is Trigger.Charger -> "when the charger is ${if (connected) "disconnected" else "connected"}"
    is Trigger.Headphones -> "when headphones are ${if (connected) "disconnected" else "connected"}"
    is Trigger.Vpn -> "when the VPN ${if (connected) "disconnects" else "connects"}"
    is Trigger.UsbDevice -> "when the USB device is ${if (connected) "unplugged" else "plugged in"}"
    is Trigger.Screen -> "when the screen turns ${if (state == ScreenState.OFF) "on" else "off"}"
    is Trigger.BatteryLevel -> "when the battery is no longer ${condition.label} $threshold%"
    is Trigger.DailyTime -> until?.let { "at ${time(it / 60, it % 60)}" }
    is Trigger.Sun -> untilOffset?.let { offset ->
        val name = if (event == SunEvent.SUNSET) "sunrise" else "sunset"
        val minutes = if (abs(offset) == 1) "1 minute" else "${abs(offset)} minutes"
        when {
            offset == 0 -> "at $name"
            offset < 0 -> "$minutes before $name"
            else -> "$minutes after $name"
        }
    }
    is Trigger.CalendarEvent -> "when the event ends"
    is Trigger.Manual, is Trigger.Share, is Trigger.NetworkChange, is Trigger.Interval, is Trigger.PhoneStart,
    is Trigger.Nfc, is Trigger.AppNotification, is Trigger.TextMessage -> null
}

class SilentWarning(val text: String, val offersDnd: Boolean)

/** From Android 15 Do Not Disturb turned on by an app is its own, and turning it off leaves schedules on. */
private const val OWN_DND = 35

/**
 * Said where a routine that puts things back sets the phone to silent. Silent is Do Not Disturb underneath, so
 * leaving it turns off schedules too.
 */
fun silentWarning(sdk: Int): SilentWarning {
    val text = "Putting this back can also turn off a Sleep or Do Not Disturb schedule that started meanwhile."
    return if (sdk >= OWN_DND) SilentWarning(text, offersDnd = true)
    else SilentWarning("$text Vibrate doesn't.", offersDnd = false)
}

/** Said where such a routine turns Do Not Disturb on, or null if Automaton's own is safe to turn off. */
fun dndWarning(sdk: Int): String? =
    "Putting this back can also turn off a Sleep or Do Not Disturb schedule that is on at that moment. Vibrate doesn't."
        .takeIf { sdk < OWN_DND }
