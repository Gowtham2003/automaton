package com.gowthamg.automaton

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import com.gowthamg.automaton.engine.RunStates
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.model.tagId
import com.gowthamg.automaton.phone.AlarmRinger
import com.gowthamg.automaton.phone.Questions
import com.gowthamg.automaton.phone.RunHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

class AutomationService : Service() {

    inner class LocalBinder : Binder() {
        val triggerManager get() = this@AutomationService.triggerManager

        /** Android drops the service's notification if it was posted before the user allowed notifications. */
        fun showNotification() = updateNotification()
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val alarmRinger by lazy { AlarmRinger(this, serviceScope) }
    private val questions by lazy { Questions(this) }
    lateinit var triggerManager: TriggerManager
        private set

    private val host = object : RunHost {
        override val isAppForeground get() = AutomationService.isAppForeground

        override fun toast(text: String, byUser: Boolean) {
            serviceScope.launch(Dispatchers.Main) {
                // Outside the app, Android only shows toasts if notifications are allowed
                if (isAppForeground || byUser) {
                    Toast.makeText(this@AutomationService, text, Toast.LENGTH_SHORT).show()
                } else {
                    updateNotification(text)
                }
            }
        }

        override fun notify(title: String, body: String, tag: String?, url: String?) =
            postNotification(title, body, tag, url)

        override fun removeNotification(tag: String) = cancelNotification(tag)

        override fun alarm(title: String, body: String) = alarmRinger.ring(title, body)

        override suspend fun ask(question: String, text: String, buttons: List<String>, maxMs: Long) =
            questions.ask(question, text, buttons, maxMs)

        override suspend fun askText(question: String, text: String, maxMs: Long) =
            questions.askText(question, text, maxMs)

        override fun routineRan(name: String) {
            if (!isAppForeground) updateNotification("Ran: $name")
        }
    }

    override fun onCreate() {
        super.onCreate()
        Logs.init(this)
        triggerManager = TriggerManager(this, serviceScope, host)
        createNotificationChannels()
        updateNotification()
        serviceScope.launch {
            RunStates.current.filterNotNull().collect { AutomationWidget.updateAll(this@AutomationService) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            serviceScope.launch {
                // Only the widget picker would be the worse for it
                runCatching { AutomationWidget.publishPreviews(this@AutomationService) }
                    .onFailure { Log.w("AutomationService", "Widget previews weren't published", it) }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_FIRE_DAILY_TIME ->
                intent.getStringExtra(EXTRA_AUTOMATION_ID)?.let { triggerManager.fireAlarmById(it) }
            ACTION_CALENDAR -> triggerManager.fireCalendar()
            ACTION_RUN -> intent.getStringExtra(EXTRA_AUTOMATION_ID)?.let { triggerManager.runById(it) }
            ACTION_RUN_SHARED -> intent.getStringExtra(EXTRA_AUTOMATION_ID)?.let {
                triggerManager.runShared(
                    it, intent.getStringExtra(EXTRA_TEXT).orEmpty(), intent.getStringExtra(EXTRA_TITLE).orEmpty()
                )
            }
            ACTION_TAG -> intent.getStringExtra(EXTRA_TAG_ID)?.let { triggerManager.runForTag(it) }
            ACTION_STOP_ALARM -> alarmRinger.stop()
            ACTION_ANSWER -> if (!questions.answer(intent) && questions.isAnswer(intent)) {
                Toast.makeText(this, "The routine is no longer waiting for an answer", Toast.LENGTH_SHORT).show()
            }
            // syncAlarms is a no-op on a freshly created service, which schedules its alarms once loaded
            ACTION_RESYNC_ALARMS -> triggerManager.syncAlarms()
            ACTION_PHONE_STARTED -> {
                triggerManager.syncAlarms()
                triggerManager.phoneStarted()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder = binder

    override fun onDestroy() {
        alarmRinger.stop()
        triggerManager.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    fun updateNotification(status: String = "Routines are active") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, buildNotification(status), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, buildNotification(status))
        }
    }

    /** With a [tag], replaces the notification that has the same one, without sounding again. */
    private fun postNotification(title: String, body: String, tag: String?, url: String?) {
        val nm = getSystemService(NotificationManager::class.java)
        val notification = Notification.Builder(this, ALERTS_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(getColor(R.color.brand_green))
            .setContentIntent(if (url == null) openAppIntent() else openLinkIntent(url, tag))
            .setOnlyAlertOnce(tag != null)
            .setAutoCancel(true)
            .build()
        if (tag == null) nm.notify(nextNotificationId(), notification)
        else nm.notify(tag, TAGGED_NOTIFICATION_ID, notification)
    }

    private fun cancelNotification(tag: String) =
        getSystemService(NotificationManager::class.java).cancel(tag, TAGGED_NOTIFICATION_ID)

    /** Opens the link the way `apps.openUrl` does. A tap may start an activity, so it needs no [OpenActivity]. */
    private fun openLinkIntent(url: String, tag: String?): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()).normalizeScheme())
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Keeps one notification's PendingIntent from being another's
        intent.identifier = tag ?: "link:${nextNotificationId()}"
        return PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannels() {
        val alerts = NotificationChannel(
            ALERTS_CHANNEL_ID,
            "From your routines",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        val background = NotificationChannel(
            CHANNEL_ID,
            "Running in the background",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps routines running in the background"
            setShowBadge(false)
        }
        val alarms = NotificationChannel(
            AlarmRinger.CHANNEL_ID,
            "Alarms from your routines",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Used to stop an alarm that is ringing"
            // AlarmRinger makes the sound
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val questions = NotificationChannel(
            Questions.CHANNEL_ID,
            "Questions from your routines",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Routines wait a few minutes for your answer"
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(alerts, questions, alarms, background))
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
        PendingIntent.FLAG_IMMUTABLE
    )

    private fun buildNotification(status: String): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Automaton")
            .setContentText(status)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(getColor(R.color.brand_green))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_FIRE_DAILY_TIME = "com.gowthamg.automaton.ACTION_FIRE_DAILY_TIME"
        const val ACTION_RESYNC_ALARMS   = "com.gowthamg.automaton.ACTION_RESYNC_ALARMS"
        const val ACTION_PHONE_STARTED   = "com.gowthamg.automaton.ACTION_PHONE_STARTED"
        const val ACTION_RUN             = "com.gowthamg.automaton.ACTION_RUN"
        const val ACTION_RUN_SHARED      = "com.gowthamg.automaton.ACTION_RUN_SHARED"
        const val ACTION_TAG             = "com.gowthamg.automaton.ACTION_TAG"
        const val ACTION_STOP_ALARM      = "com.gowthamg.automaton.ACTION_STOP_ALARM"
        const val ACTION_CALENDAR        = "com.gowthamg.automaton.ACTION_CALENDAR"
        const val ACTION_ANSWER          = "com.gowthamg.automaton.ACTION_ANSWER"
        const val EXTRA_AUTOMATION_ID    = "automation_id"
        private const val EXTRA_TEXT     = "text"
        private const val EXTRA_TITLE    = "title"
        private const val EXTRA_TAG_ID   = "tag_id"

        const val CHANNEL_ID = "automaton_automations"
        const val ALERTS_CHANNEL_ID = "alerts"
        private const val NOTIFICATION_ID = 1
        /** Of every notification with a tag, which tells them apart. */
        private const val TAGGED_NOTIFICATION_ID = 0
        private val notifyCounter = AtomicInteger(100)

        fun nextNotificationId(): Int = notifyCounter.getAndIncrement()

        @Volatile var isAppForeground = false

        /** Start it as a foreground service to run an automation the user tapped outside the app. */
        fun runIntent(context: Context, automationId: String): Intent = Intent(context, AutomationService::class.java)
            .setAction(ACTION_RUN)
            .putExtra(EXTRA_AUTOMATION_ID, automationId)

        /** Start it as a foreground service to run an automation with text shared from another app. */
        fun shareIntent(context: Context, automationId: String, text: String, title: String): Intent =
            Intent(context, AutomationService::class.java)
                .setAction(ACTION_RUN_SHARED)
                .putExtra(EXTRA_AUTOMATION_ID, automationId)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_TITLE, title)

        /** Start it as a foreground service to run the automations for an NFC tag, see [tagId]. */
        fun tagIntent(context: Context, tagId: String): Intent = Intent(context, AutomationService::class.java)
            .setAction(ACTION_TAG)
            .putExtra(EXTRA_TAG_ID, tagId)
    }
}
