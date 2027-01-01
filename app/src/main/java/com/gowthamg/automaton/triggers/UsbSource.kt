package com.gowthamg.automaton.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.core.content.IntentCompat
import com.gowthamg.automaton.model.Trigger
import org.json.JSONObject

/** Devices for which the phone is the USB host, which says nothing about chargers or computers. */
internal class UsbSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    private var isRegistered = false

    override fun sync() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.UsbDevice } }
        if (needed && !isRegistered) register()
        else if (!needed && isRegistered) unregister()
    }

    override fun close() {
        if (isRegistered) unregister()
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java) ?: return
            val connected = intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED
            val data = JSONObject()
                .put("connected", connected)
                .put("name", device.productName.orEmpty())
                .put("vendorId", device.vendorId)
                .put("productId", device.productId)
            host.fireAll(Trigger.UsbDevice(connected), data)
        }
    }

    private fun register() {
        val filter = IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED)
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        // Only the system can send these, so no export flag is needed
        context.registerReceiver(receiver, filter)
        isRegistered = true
    }

    private fun unregister() {
        context.unregisterReceiver(receiver)
        isRegistered = false
    }
}
