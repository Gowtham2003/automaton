package com.gowthamg.automaton.ui.trigger

import com.gowthamg.automaton.model.Trigger

/**
 * The other triggers that take their Wi-Fi network from the one at [index], so that a routine for joining and
 * leaving one network asks for it once. Only the first Wi-Fi trigger leads, so a later one can still be given
 * another network. It takes along those for the opposite change that have the same network as it has now.
 */
fun List<Trigger>.sharingWifiName(index: Int): List<Int> {
    val lead = getOrNull(index) as? Trigger.Wifi ?: return emptyList()
    if (indexOfFirst { it is Trigger.Wifi } != index) return emptyList()
    return indices.filter { i ->
        val other = this[i]
        other is Trigger.Wifi && other.connected != lead.connected && other.ssid == lead.ssid
    }
}
