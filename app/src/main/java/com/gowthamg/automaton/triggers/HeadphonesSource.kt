package com.gowthamg.automaton.triggers

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.gowthamg.automaton.ChangeDetector
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.launchAwake
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONObject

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

internal class HeadphonesSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    // Null while the callback isn't registered
    private var headphoneChanges: ChangeDetector<Boolean>? = null
    private var latestHeadphones = false
    private var headphoneSettleJob: Job? = null

    override fun sync() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Headphones } }
        if (needed && headphoneChanges == null) registerHeadphones()
        else if (!needed && headphoneChanges != null) unregisterHeadphones()
    }

    override fun close() {
        if (headphoneChanges != null) unregisterHeadphones()
    }

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = onHeadphones(hasHeadphones())
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = onHeadphones(hasHeadphones())
    }

    private fun hasHeadphones() = context.hasHeadphonesNow()

    /** Waits, since Bluetooth headphones can drop out briefly while they connect. */
    private fun onHeadphones(connected: Boolean) {
        if (connected == latestHeadphones) return
        latestHeadphones = connected
        headphoneSettleJob?.cancel()
        headphoneSettleJob = host.launchAwake(HEADPHONES_SETTLE_MS + LOAD_WAKE_MS) {
            delay(HEADPHONES_SETTLE_MS)
            if (headphoneChanges?.update(connected) == true) {
                host.fireAll(Trigger.Headphones(connected), JSONObject().put("connected", connected))
            }
        }
    }

    private fun registerHeadphones() {
        // Registering reports what is already connected; that isn't a change
        latestHeadphones = hasHeadphones()
        headphoneChanges = ChangeDetector(latestHeadphones)
        context.getSystemService(AudioManager::class.java)
            .registerAudioDeviceCallback(audioCallback, Handler(Looper.getMainLooper()))
    }

    private fun unregisterHeadphones() {
        context.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCallback)
        headphoneSettleJob?.cancel()
        headphoneChanges = null
    }

    private companion object {
        const val HEADPHONES_SETTLE_MS = 2_000L
    }
}
