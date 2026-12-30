package com.gowthamg.automaton.triggers

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.gowthamg.automaton.ChangeDetector
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.launchAwake
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONObject

internal class VpnSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    private var isRegistered = false
    private val networks = mutableSetOf<Network>()
    // Null until the VPNs that were already connected have been reported; that isn't a change
    private var changes: ChangeDetector<Boolean>? = null
    private var settleJob: Job? = null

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
        settleJob?.cancel()
        settleJob = host.launchAwake(SETTLE_MS + LOAD_WAKE_MS) {
            delay(SETTLE_MS)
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
        settleJob = host.launchAwake(SETTLE_MS + LOAD_WAKE_MS) {
            delay(SETTLE_MS)
            changes = ChangeDetector(networks.isNotEmpty())
        }
    }

    private fun unregister() {
        context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback)
        settleJob?.cancel()
        changes = null
        networks.clear()
        isRegistered = false
    }

    private companion object {
        const val SETTLE_MS = 2_000L
    }
}
