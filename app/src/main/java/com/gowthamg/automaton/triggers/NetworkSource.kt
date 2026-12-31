package com.gowthamg.automaton.triggers

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import com.gowthamg.automaton.ChangeDetector
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.Trigger
import com.gowthamg.automaton.launchAwake
import com.gowthamg.automaton.networkTypeOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONObject

internal class NetworkSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    // Null while the callback isn't registered
    private var networkChanges: ChangeDetector<String>? = null
    private var latestNetworkType = ""
    private var networkSettleJob: Job? = null

    override fun sync() {
        val needed = host.automations.any { it.enabled && Trigger.NetworkChange in it.triggers }
        if (needed && networkChanges == null) registerNetworkCallback()
        else if (!needed && networkChanges != null) unregisterNetworkCallback()
    }

    override fun close() {
        if (networkChanges != null) unregisterNetworkCallback()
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
        if (type == latestNetworkType) return
        latestNetworkType = type
        networkSettleJob?.cancel()
        networkSettleJob = host.launchAwake(NETWORK_SETTLE_MS + LOAD_WAKE_MS) {
            delay(NETWORK_SETTLE_MS)
            if (networkChanges?.update(type) == true) {
                host.fireAll(Trigger.NetworkChange, JSONObject().put("network", type).put("connected", type != "none"))
            }
        }
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        // Registering reports the current network straight away; that isn't a change
        latestNetworkType = networkTypeOf(cm.activeNetwork?.let { cm.getNetworkCapabilities(it) })
        networkChanges = ChangeDetector(latestNetworkType)
        cm.registerDefaultNetworkCallback(networkCallback, Handler(Looper.getMainLooper()))
    }

    private fun unregisterNetworkCallback() {
        context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        networkSettleJob?.cancel()
        networkChanges = null
    }

    private companion object {
        const val NETWORK_SETTLE_MS = 2_000L
    }
}
