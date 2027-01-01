package com.gowthamg.automaton.phone

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import com.gowthamg.automaton.model.PlugType

/** What the last broadcast said, so that conditions agree with the triggers. */
internal fun Context.batteryStatus(): Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

internal fun Context.currentBatteryLevel(): Int = batteryStatus()?.batteryLevel()
    ?: getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

internal fun Context.isPluggedInNow(): Boolean = batteryStatus()?.isPluggedIn() == true

/** The battery level in percent, and what powers the phone, which is null while unplugged. */
internal fun Context.currentPower(): Pair<Int, PlugType?> {
    val status = batteryStatus()
    val level = status?.batteryLevel()
        ?: getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return level to status?.plugType()
}

/** In percent, or null if the broadcast doesn't say. */
internal fun Intent.batteryLevel(): Int? {
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level >= 0 && scale > 0) level * 100 / scale else null
}

/** Any power source counts, even if the battery is full and not charging. */
internal fun Intent.isPluggedIn() = plugType() != null

/** Null while unplugged. */
@SuppressLint("InlinedApi") // Older versions never report a dock
internal fun Intent.plugType(): PlugType? = when (getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
    0 -> null
    BatteryManager.BATTERY_PLUGGED_AC -> PlugType.AC
    BatteryManager.BATTERY_PLUGGED_USB -> PlugType.USB
    BatteryManager.BATTERY_PLUGGED_WIRELESS -> PlugType.WIRELESS
    BatteryManager.BATTERY_PLUGGED_DOCK -> PlugType.DOCK
    else -> PlugType.ANY
}

@SuppressLint("InlinedApi") // Older versions never report a BLE headset
private val HEADPHONE_TYPES = setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_HEARING_AID
)

internal fun Context.hasHeadphonesNow(): Boolean = getSystemService(AudioManager::class.java)
    .getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONE_TYPES }
