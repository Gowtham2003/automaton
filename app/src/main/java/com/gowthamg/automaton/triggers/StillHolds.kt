package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.model.Occurrence
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.UNREADABLE_SSID
import com.gowthamg.automaton.model.endAt
import com.gowthamg.automaton.model.isMet
import com.gowthamg.automaton.model.isOn

// Whether an End was missed, for example because the phone was off when it happened.

/** What could be read of the phone. */
data class Readings(
    val plug: PlugType?,
    val battery: Int,
    val screenOn: Boolean,
    val headphones: Boolean,
    val vpn: Boolean,
    val usb: Boolean,
    /** The network's name, null without Wi-Fi, or [UNREADABLE_SSID]. */
    val wifi: String?,
    /** Whether the phone was restarted since the start being looked at. */
    val rebooted: Boolean,
    /** Null if the calendar couldn't be read. */
    val events: List<Occurrence>?,
    val now: Long
)

/** Whether what [trigger] began at [since] is still so, or null if that can't be told. */
fun stillHolds(trigger: Trigger, since: Long, r: Readings): Boolean? = when (trigger) {
    is Trigger.Charger -> (r.plug != null && (trigger.source == PlugType.ANY || trigger.source == r.plug)) ==
        trigger.connected
    is Trigger.Headphones -> r.headphones == trigger.connected
    is Trigger.Vpn -> r.vpn == trigger.connected
    is Trigger.UsbDevice -> r.usb == trigger.connected
    is Trigger.Wifi -> when {
        trigger.ssid.isEmpty() -> (r.wifi != null) == trigger.connected
        r.wifi == UNREADABLE_SSID -> null
        else -> (r.wifi == trigger.ssid) == trigger.connected
    }
    is Trigger.Screen -> r.screenOn == (trigger.state != ScreenState.OFF)
    is Trigger.BatteryLevel -> trigger.isMet(r.battery)
    // A restart disconnects everything, and what reconnects fires again
    is Trigger.Bluetooth -> if (r.rebooted) false else null
    is Trigger.DailyTime, is Trigger.Sun -> endAt(trigger, since)?.let { r.now < it }
    is Trigger.CalendarEvent -> r.events?.let { trigger.isOn(it, r.now) }
    is Trigger.Manual, is Trigger.Share, is Trigger.NetworkChange, is Trigger.Interval, is Trigger.PhoneStart,
    is Trigger.Nfc, is Trigger.AppNotification, is Trigger.TextMessage -> null
}
