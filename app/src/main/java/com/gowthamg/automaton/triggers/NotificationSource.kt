package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.NotificationListener
import com.gowthamg.automaton.model.ShownNotification
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.notificationData
import com.gowthamg.automaton.phone.appLabel

/** Android binds [NotificationListener] itself, so this only says who is listening. */
internal class NotificationSource(private val host: TriggerHost) : TriggerSource {
    private val context = host.context

    override fun sync() {
        val needed = host.automations.any { it.enabled && it.readsNotifications }
        NotificationListener.listen(context, if (needed) ::onNotification else null)
    }

    private fun onNotification(shown: ShownNotification) {
        host.automations.filter { it.enabled }.forEach { automation ->
            val trigger = automation.triggers.filterIsInstance<Trigger.AppNotification>()
                .firstOrNull { it.isFor(shown) } ?: return@forEach
            val data = notificationData(shown, context.appLabel(shown.app) ?: shown.app, automation.permissions)
            host.fire(automation, trigger, data, null)
        }
    }

    override fun close() = NotificationListener.pause()
}
