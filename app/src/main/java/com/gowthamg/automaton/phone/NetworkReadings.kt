package com.gowthamg.automaton.phone

import android.net.NetworkCapabilities
import com.gowthamg.automaton.model.UNREADABLE_SSID

/** The name in an Android SSID, which is in quotes unless it isn't text or can't be read. */
fun ssidName(raw: String?): String = when {
    raw == null || raw == "<unknown ssid>" -> UNREADABLE_SSID
    raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"') -> raw.substring(1, raw.length - 1).trim()
    else -> raw
}

/** Network type as exposed to scripts; null means no network. */
fun networkTypeOf(caps: NetworkCapabilities?): String = when {
    caps == null -> "none"
    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)     -> "wifi"
    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
    else -> "other"
}
