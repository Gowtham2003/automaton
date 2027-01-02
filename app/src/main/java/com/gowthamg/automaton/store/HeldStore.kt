package com.gowthamg.automaton.store

import android.content.Context
import androidx.core.content.edit
import com.gowthamg.automaton.model.Held
import com.gowthamg.automaton.model.HeldJson
import com.gowthamg.automaton.model.Trigger

/** Identifies a trigger among those that started a routine. */
fun startKey(trigger: Trigger) = AutomationJson.encodeTriggers(listOf(trigger))

/** Where what routines hold is kept. */
interface HeldSaver {
    var held: Held
}

/**
 * Written at once, not in the background: a value has to be saved before it is changed, and the process can
 * die right after.
 */
class HeldStore(context: Context) : HeldSaver {
    private val prefs = context.getSharedPreferences("putback", Context.MODE_PRIVATE)

    override var held: Held
        get() = HeldJson.decode(prefs.getString(KEY, null))
        set(value) = prefs.edit(commit = true) { putString(KEY, HeldJson.encode(value)) }

    private companion object {
        const val KEY = "held"
    }
}
