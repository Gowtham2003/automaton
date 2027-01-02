package com.gowthamg.automaton.triggers

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.joinParts
import com.gowthamg.automaton.model.textData

/** Text messages. Registered only while needed; Android delivers them once the user allows it. */
internal class SmsSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context
    private var registered = false

    override fun sync() {
        val needed = host.automations.any { it.enabled && it.readsTexts }
        if (needed && !registered) register() else if (!needed && registered) unregister()
    }

    override fun close() {
        if (registered) unregister()
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
            // A long message arrives in parts, all in one broadcast. Android leaves null for one it can't read.
            val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent).orEmpty().filterNotNull()
            val message = joinParts(parts.map { it.displayOriginatingAddress to it.displayMessageBody }) ?: return
            val matches = { trigger: Trigger -> trigger is Trigger.TextMessage && trigger.isFor(message) }
            host.automations.runsFor(matches).forEach { (automation, trigger) ->
                host.fire(automation, trigger, textData(message, automation.permissions), null)
            }
        }
    }

    private fun register() {
        // Exported, since the phone app's process sends it. Only the system may, so another app can't fake a text.
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION),
            Manifest.permission.BROADCAST_SMS, null, ContextCompat.RECEIVER_EXPORTED
        )
        registered = true
    }

    private fun unregister() {
        context.unregisterReceiver(receiver)
        registered = false
    }
}
