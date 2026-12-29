package com.gowthamg.automaton.triggers

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.IntentCompat
import com.gowthamg.automaton.BluetoothTracker
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.launchAwake
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONObject

internal class BluetoothSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    // Null while the receiver isn't registered
    private var bluetoothTracker: BluetoothTracker? = null
    private val bluetoothSettleJobs = mutableMapOf<String, Job>()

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
        bluetoothSettleJobs[address]?.cancel()
        bluetoothSettleJobs[address] = host.launchAwake(BLUETOOTH_SETTLE_MS + LOAD_WAKE_MS) {
            delay(BLUETOOTH_SETTLE_MS)
            val connected = bluetoothTracker?.settle(address) ?: return@launchAwake
            host.automations.filter { it.enabled }.forEach { automation ->
                // Once, even if it is also for any device
                val trigger = automation.triggers.filterIsInstance<Trigger.Bluetooth>()
                    .filter { it.isFor(address, connected) }.maxByOrNull { it.address } ?: return@forEach
                val data = JSONObject().put("name", trigger.name).put("connected", connected)
                host.fire(automation, trigger.displayName, data, null)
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
        bluetoothSettleJobs.values.forEach { it.cancel() }
        bluetoothSettleJobs.clear()
        bluetoothTracker = null
    }

    private companion object {
        const val BLUETOOTH_SETTLE_MS = 2_000L
        const val EXTRA_TRANSPORT = "android.bluetooth.device.extra.TRANSPORT"
    }
}
