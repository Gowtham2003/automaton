package com.gowthamg.automaton.store

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.gowthamg.automaton.model.bootWasMissed

/** Notes which restarts of the phone Android started Automaton after. */
class BootStarts(context: Context) {
    private val resolver = context.contentResolver
    private val prefs = context.getSharedPreferences("boot", Context.MODE_PRIVATE)
    private val boot get() = Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, 0)

    /** Android has started Automaton after this restart. */
    fun started() = prefs.edit { putInt("started", boot) }

    fun dismiss() = prefs.edit { putInt("dismissed", boot) }

    /** See [bootWasMissed]. Also notes the restart in which this was first asked. */
    fun isMissed(): Boolean {
        val boot = boot
        if (!prefs.contains("first")) prefs.edit { putInt("first", boot) }
        return bootWasMissed(
            boot, prefs.getInt("first", boot), prefs.getInt("started", 0), prefs.getInt("dismissed", 0),
            SystemClock.elapsedRealtime()
        )
    }
}
