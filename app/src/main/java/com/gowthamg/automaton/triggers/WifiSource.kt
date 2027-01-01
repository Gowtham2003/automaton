package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.UNREADABLE_SSID
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import com.gowthamg.automaton.LOAD_WAKE_MS
import com.gowthamg.automaton.WifiTracker
import com.gowthamg.automaton.launchAwake
import com.gowthamg.automaton.ssidName
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.json.JSONObject

internal class WifiSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    // Null while no enabled automation needs it
    private var wifiCallback: WifiCallback? = null
    private var latestWifi: String? = null
    private var wifiSettleJob: Job? = null

    /** The network last read: null without one. */
    val latest get() = latestWifi

    override fun sync() {
        val using = host.automations.filter { it.enabled && it.usesWifi }
        // Reading names counts as using the location, so only do it for automations that need one
        val readNames = using.any { it.usesWifiNames }
        if (using.isNotEmpty() && wifiCallback?.readNames == readNames) return
        unregisterWifiCallback()
        if (using.isNotEmpty()) registerWifiCallback(readNames)
    }

    /** Call when Wi-Fi names may have become readable. */
    fun restart() {
        unregisterWifiCallback()
        sync()
    }

    suspend fun awaitSettled() {
        while (wifiSettleJob?.isActive == true) wifiSettleJob?.join()
    }

    override fun close() = unregisterWifiCallback()

    // — Wi-Fi trigger —

    /** Follows Wi-Fi itself, since the default network may be a VPN or mobile data. */
    private inner class WifiCallback : ConnectivityManager.NetworkCallback {
        val readNames: Boolean
        val tracker = WifiTracker()
        private var current: Network? = null

        constructor(readNames: Boolean) : super() {
            this.readNames = readNames
        }

        @RequiresApi(Build.VERSION_CODES.S)
        constructor(readNames: Boolean, flags: Int) : super(flags) {
            this.readNames = readNames
        }

        override fun onAvailable(network: Network) {
            current = network
        }

        // Follows onAvailable
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (network == current) onWifi(if (readNames) readName(caps) else UNREADABLE_SSID)
        }

        override fun onLost(network: Network) {
            // The next network may already have replaced this one
            if (network != current) return
            current = null
            onWifi(null)
        }
    }

    private fun readName(caps: NetworkCapabilities): String {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            caps.transportInfo as? WifiInfo
        } else {
            @Suppress("DEPRECATION")
            context.applicationContext.getSystemService(WifiManager::class.java).connectionInfo
        }
        return ssidName(info?.ssid)
    }

    private fun onWifi(ssid: String?) {
        if (ssid == latestWifi) return
        latestWifi = ssid
        settleWifi()
    }

    private fun settleWifi() {
        wifiSettleJob?.cancel()
        wifiSettleJob = host.launchAwake(NETWORK_SETTLE_MS + LOAD_WAKE_MS) {
            delay(NETWORK_SETTLE_MS)
            wifiCallback?.tracker?.update(latestWifi)?.forEach {
                host.fireAll(it, JSONObject().put("name", it.ssid).put("connected", it.connected))
            }
        }
    }

    private fun registerWifiCallback(readNames: Boolean) {
        val callback = if (readNames && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            WifiCallback(readNames, ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO)
        } else {
            WifiCallback(readNames)
        }
        wifiCallback = callback
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        context.getSystemService(ConnectivityManager::class.java)
            .registerNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
        // The first settled reading only sets the starting point. Nothing is reported without Wi-Fi.
        latestWifi = null
        settleWifi()
    }

    private fun unregisterWifiCallback() {
        wifiSettleJob?.cancel()
        wifiCallback?.let { context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) }
        wifiCallback = null
    }

    private companion object {
        const val NETWORK_SETTLE_MS = 2_000L
    }
}
