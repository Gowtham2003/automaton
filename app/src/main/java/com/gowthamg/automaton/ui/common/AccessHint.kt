package com.gowthamg.automaton.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.gowthamg.automaton.model.Access

internal fun Access.hint(): String = when (this) {
    Access.BACKGROUND -> "Android may stop your routines until you let Automaton run in the background."
    Access.WIFI_NAMES -> "To recognise a Wi-Fi network by name, Android needs location switched on and " +
        "allowed all the time. Automaton only reads the network's name."
    Access.CALENDAR -> "To use your calendar in your routines, Automaton needs to read it."
    Access.CALENDAR_EDIT -> "To add events to your calendar, Automaton needs to be allowed to read and change it."
    Access.BLUETOOTH -> "To notice your Bluetooth devices, Automaton needs access to nearby devices."
    Access.SMS -> "To react to text messages, Automaton needs permission to receive them. If Android won't " +
        "let you allow it, open Automaton's App info, tap ⋮ and Allow restricted settings."
    Access.READ_NOTIFICATIONS -> "To notice other apps' notifications or see what's playing, Automaton needs " +
        "notification access. It only looks while a routine needs it."
    Access.DO_NOT_DISTURB -> "To silence your phone, Automaton needs Do Not Disturb access. Choose Automaton in " +
        "the list that opens."
    Access.SYSTEM_SETTINGS -> "To change the screen's brightness or timeout, Automaton needs permission to " +
        "modify system settings."
    Access.DISPLAY_OVER_APPS -> "To open apps and links while you aren't using Automaton, it needs to be " +
        "allowed to display over other apps. It draws nothing over them."
    Access.EXACT_ALARMS -> "Routines set for a time may run late until you allow exact alarms."
    Access.NOTIFICATIONS -> "Your routines can't show notifications until you allow them."
}
