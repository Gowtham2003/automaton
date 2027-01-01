package com.gowthamg.automaton.triggers

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.phone.networkTypeOf
import org.json.JSONObject

internal class NetworkSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    // Null while the callback isn't registered
    private var networkType: SettledValue<String>? = null

    override fun sync() {
        val needed = host.automations.any { it.enabled && Trigger.NetworkChange in it.triggers }
        if (needed && networkType == null) registerNetworkCallback()
        else if (!needed && networkType != null) unregisterNetworkCallback()
    }

    override fun close() {
        if (networkType != null) unregisterNetworkCallback()
    }

    // Tracks the default network. onCapabilitiesChanged always follows onAvailable, and also
    // fires for every signal or bandwidth change, hence the comparison in onNetworkType.
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) = onNetworkType(networkTypeOf(null))
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
            onNetworkType(networkTypeOf(caps))
    }

    /** Waits for the network to settle, so a Wi-Fi to cellular handover fires once with the final type. */
    private fun onNetworkType(type: String) {
        networkType?.report(type) { _, settled ->
            val data = JSONObject().put("network", settled).put("connected", settled != "none")
            host.fireAll(Trigger.NetworkChange, data)
        }
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        // Registering reports the current network straight away; that isn't a change
        val current = networkTypeOf(cm.activeNetwork?.let { cm.getNetworkCapabilities(it) })
        networkType = SettledValue(current, host.settling())
        cm.registerDefaultNetworkCallback(networkCallback, Handler(Looper.getMainLooper()))
    }

    private fun unregisterNetworkCallback() {
        context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        networkType?.cancel()
        networkType = null
    }
}
