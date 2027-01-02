package com.gowthamg.automaton.access

import android.os.Build

/** Xiaomi, Redmi and POCO phones have an Autostart switch, off for new apps. Android can't say whether it is on. */
val hasAutostartSwitch: Boolean get() = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)
