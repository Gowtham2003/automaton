package com.gowthamg.automaton.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.Trigger
import org.json.JSONObject
import java.util.Locale

internal class ScreenSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context
    private var screenReceiverRegistered = false

    override fun sync() {
        val needed = host.automations.any { a -> a.enabled && a.triggers.any { it is Trigger.Screen } }
        if (needed && !screenReceiverRegistered) registerScreenReceiver()
        else if (!needed && screenReceiverRegistered) unregisterScreenReceiver()
    }

    override fun close() {
        if (screenReceiverRegistered) unregisterScreenReceiver()
    }

    /** These can't be declared in the manifest. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = when (intent.action) {
                Intent.ACTION_SCREEN_ON -> ScreenState.ON
                Intent.ACTION_SCREEN_OFF -> ScreenState.OFF
                Intent.ACTION_USER_PRESENT -> ScreenState.UNLOCKED
                else -> return
            }
            host.fireAll(Trigger.Screen(state), JSONObject().put("state", state.name.lowercase(Locale.ROOT)))
        }
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        // Exported, since the unlock is sent by System UI rather than the system itself
        ContextCompat.registerReceiver(context, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        screenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        context.unregisterReceiver(screenReceiver)
        screenReceiverRegistered = false
    }
}
