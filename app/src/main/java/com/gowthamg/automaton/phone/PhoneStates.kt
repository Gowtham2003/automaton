package com.gowthamg.automaton.phone

import com.gowthamg.automaton.model.PhoneSetting

/** Reads and writes the settings that can be put back, as text: see AndroidPhoneStates. */
interface PhoneStates {
    /** Null if it can't be read, as the torch, or Do Not Disturb from Android 15 on. */
    fun read(setting: PhoneSetting): String?

    /** Throws if Android refuses. */
    fun write(setting: PhoneSetting, value: String)

    /** Whether anything has turned Do Not Disturb on. */
    fun isDndOn(): Boolean
}
