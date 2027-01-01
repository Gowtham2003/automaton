package com.gowthamg.automaton.triggers

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.gowthamg.automaton.model.Trigger
import org.json.JSONObject

internal class VpnSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    private var isRegistered = false
    private val networks = mutableSetOf<Network>()
    // Null until the VPNs that were already connected have been reported; that isn't a change
    private var changes: ChangeDetector<Boolean>? = null
    private val settling = host.settling()

    override fun sync() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Vpn } }
        if (needed && !isRegistered) register()
        else if (!needed && isRegistered) unregister()
    }

    override fun close() {
        if (isRegistered) unregister()
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            networks.add(network)
            settle()
        }

        override fun onLost(network: Network) {
            networks.remove(network)
            settle()
        }
    }

    /** Waits, since a VPN that reconnects, such as after a change of network, drops briefly. */
    private fun settle() {
        if (changes == null) return
        settling.after {
            val connected = networks.isNotEmpty()
            if (changes?.update(connected) == true) {
                host.fireAll(Trigger.Vpn(connected), JSONObject().put("connected", connected))
            }
        }
    }

    private fun register() {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        // Without this, a VPN that leaves Automaton out isn't reported
        if (Build.VERSION.SDK_INT >= 31) request.setIncludeOtherUidNetworks(true)
        context.getSystemService(ConnectivityManager::class.java)
            .registerNetworkCallback(request.build(), callback, Handler(Looper.getMainLooper()))
        isRegistered = true
        settling.after {
            changes = ChangeDetector(networks.isNotEmpty())
        }
    }

    private fun unregister() {
        context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback)
        settling.cancel()
        changes = null
        networks.clear()
        isRegistered = false
    }
}
