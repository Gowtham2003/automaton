package com.gowthamg.automaton.triggers

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.IntentCompat
import com.gowthamg.automaton.model.Trigger
import org.json.JSONObject

internal class BluetoothSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    // Null while the receiver isn't registered
    private var bluetoothTracker: BluetoothTracker? = null
    /** One wait per device, by its address. */
    private val settlings = mutableMapOf<String, Settling>()

    override fun sync() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Bluetooth } }
        if (needed && bluetoothTracker == null) registerBluetooth()
        else if (!needed && bluetoothTracker != null) unregisterBluetooth()
    }

    override fun close() {
        if (bluetoothTracker != null) unregisterBluetooth()
    }

    /** Android 12+ only delivers these with [Access.BLUETOOTH], which it checks each time. */
    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_OFF) {
                    bluetoothTracker?.recordAllGone()?.forEach { settleBluetooth(it) }
                }
                return
            }
            val address = IntentCompat
                .getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)?.address ?: return
            // Missing before Android 13
            val transport = intent.getIntExtra(EXTRA_TRANSPORT, 0)
            bluetoothTracker?.record(address, transport, intent.action == BluetoothDevice.ACTION_ACL_CONNECTED)
            settleBluetooth(address)
        }
    }

    private fun settleBluetooth(address: String) {
        settlings.getOrPut(address, host::settling).after {
            val connected = bluetoothTracker?.settle(address) ?: return@after
            val anyLinked = bluetoothTracker?.anyLinked == true
            host.end { _, t ->
                t is Trigger.Bluetooth && t.connected != connected &&
                    // "Any device" is connected until the last one goes
                    (t.address == address || t.address.isEmpty() && (connected || !anyLinked))
            }
            val matches = { trigger: Trigger -> trigger is Trigger.Bluetooth && trigger.isFor(address, connected) }
            host.automations.runsFor(matches).forEach { (automation, trigger) ->
                val data = JSONObject().put("name", (trigger as Trigger.Bluetooth).name).put("connected", connected)
                host.fire(automation, trigger, data, null)
            }
        }
    }

    private fun registerBluetooth() {
        bluetoothTracker = BluetoothTracker()
        context.registerReceiver(bluetoothReceiver, IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        })
    }

    private fun unregisterBluetooth() {
        context.unregisterReceiver(bluetoothReceiver)
        settlings.values.forEach { it.cancel() }
        settlings.clear()
        bluetoothTracker = null
    }

    private companion object {
        const val EXTRA_TRANSPORT = "android.bluetooth.device.extra.TRANSPORT"
    }
}
