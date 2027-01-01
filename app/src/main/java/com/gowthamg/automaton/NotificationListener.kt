package com.gowthamg.automaton

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.gowthamg.automaton.model.ShownNotification
import com.gowthamg.automaton.triggers.NotificationTracker

/**
 * Android binds this while the user allows it, and it passes other apps' notifications to
 * [TriggerManager]. It asks Android to unbind it while no automation needs it, so that Automaton doesn't
 * see notifications for nothing. Everything here is called on the main thread.
 */
class NotificationListener : NotificationListenerService() {

    private val tracker = NotificationTracker()

    override fun onListenerConnected() {
        connected = this
        when (isNeeded) {
            true -> runCatching { activeNotifications }.getOrNull().orEmpty().forEach { read(it) }
            false -> requestUnbind()
            // Android started the process just for this. The service will tell whether it is needed.
            null -> try {
                startForegroundService(Intent(this, AutomationService::class.java))
            } catch (_: IllegalStateException) {
                // Not allowed from the background; Android restarts the service itself
            }
        }
    }

    override fun onListenerDisconnected() {
        if (connected == this) connected = null
    }

    override fun onDestroy() {
        if (connected == this) connected = null
        super.onDestroy()
    }

    override fun onNotificationPosted(posted: StatusBarNotification) {
        val shown = read(posted) ?: return
        onShown?.invoke(shown)
    }

    override fun onNotificationRemoved(removed: StatusBarNotification) = tracker.remove(removed.key)

    /** Null if it isn't new, or isn't something an automation should react to. */
    private fun read(posted: StatusBarNotification): ShownNotification? {
        val notification = posted.notification
        // Automaton's own could start the automation that showed it. A summary only repeats the others in its group.
        val ignored = Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or
            Notification.FLAG_FOREGROUND_SERVICE
        if (posted.packageName == packageName || notification.flags and ignored != 0) return null

        val extras = notification.extras
        val message = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
            ?.messages?.lastOrNull()
        val shown = ShownNotification(
            app = posted.packageName,
            title = extras.text(Notification.EXTRA_TITLE),
            text = extras.text(Notification.EXTRA_BIG_TEXT).ifEmpty { extras.text(Notification.EXTRA_TEXT) }.ifEmpty {
                extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().joinToString("\n")
            },
            sentAt = message?.timestamp ?: 0
        )
        val isNew = tracker.update(posted.key, shown)
        // A chat's notification also changes when the user replies from it
        val isOwnReply = message != null && message.person == null
        return shown.takeIf { isNew && !isOwnReply && (it.title.isNotEmpty() || it.text.isNotEmpty()) }
    }

    private fun Bundle.text(key: String) = getCharSequence(key)?.toString().orEmpty().trim()

    companion object {
        private var connected: NotificationListener? = null
        private var onShown: ((ShownNotification) -> Unit)? = null

        /** Null until the saved automations are loaded. */
        private var isNeeded: Boolean? = null

        /** Listens with [onShown], or stops if it is null. */
        fun listen(context: Context, onShown: ((ShownNotification) -> Unit)?) {
            val wasNeeded = isNeeded
            this.onShown = onShown
            isNeeded = onShown != null
            val listener = connected
            when {
                onShown == null -> listener?.requestUnbind()
                // Otherwise Android binds it as soon as the user allows it
                listener == null -> if (isAllowed(context)) requestRebind(component(context))
                // Those already there aren't new
                wasNeeded != true -> listener.onListenerConnected()
            }
        }

        /** For when the service stops: Android may restart it, so stay bound. */
        fun pause() {
            onShown = null
            isNeeded = null
        }

        fun isAllowed(context: Context) = context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(component(context))

        fun component(context: Context) = ComponentName(context, NotificationListener::class.java)
    }
}
