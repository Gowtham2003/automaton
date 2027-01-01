package com.gowthamg.automaton.triggers

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.phone.hasHeadphonesNow
import org.json.JSONObject

internal class HeadphonesSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    // Null while the callback isn't registered
    private var headphones: SettledValue<Boolean>? = null

    override fun sync() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Headphones } }
        if (needed && headphones == null) registerHeadphones()
        else if (!needed && headphones != null) unregisterHeadphones()
    }

    override fun close() {
        if (headphones != null) unregisterHeadphones()
    }

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = onHeadphones(hasHeadphones())
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = onHeadphones(hasHeadphones())
    }

    private fun hasHeadphones() = context.hasHeadphonesNow()

    /** Waits, since Bluetooth headphones can drop out briefly while they connect. */
    private fun onHeadphones(connected: Boolean) {
        headphones?.report(connected) { _, settled ->
            host.fireAll(Trigger.Headphones(settled), JSONObject().put("connected", settled))
        }
    }

    private fun registerHeadphones() {
        // Registering reports what is already connected; that isn't a change
        headphones = SettledValue(hasHeadphones(), host.settling())
        context.getSystemService(AudioManager::class.java)
            .registerAudioDeviceCallback(audioCallback, Handler(Looper.getMainLooper()))
    }

    private fun unregisterHeadphones() {
        context.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCallback)
        headphones?.cancel()
        headphones = null
    }
}
