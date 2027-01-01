package com.gowthamg.automaton.phone

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.gowthamg.automaton.AutomationService
import com.gowthamg.automaton.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Rings the phone's alarm sound for a script until the user stops it from the notification. It uses
 * the alarm volume, so it is heard in silent mode. Main thread only.
 */
class AlarmRinger(private val context: Context, private val scope: CoroutineScope) {

    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .build()
    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Automaton:alarm")
        .apply { setReferenceCounted(false) }

    private var ringtone: Ringtone? = null
    private var timeout: Job? = null

    /** Replaces an alarm that is already ringing. */
    fun ring(title: String, text: String) {
        silence()
        // Without a notification there is nothing to stop it with
        val limit = if (canShowNotification()) MAX_MS else MAX_UNSTOPPABLE_MS
        wakeLock.acquire(limit + 1_000)
        notifications.notify(NOTIFICATION_ID, notification(title, text, isRinging = true))
        audio.requestAudioFocus(focus)
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ringtone = RingtoneManager.getRingtone(context, uri)?.apply {
            audioAttributes = attributes
            isLooping = true
            play()
        }
        // Without these attributes Android ignores vibration from the background
        @Suppress("DEPRECATION")
        context.vibrator().vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 600), 0), attributes)
        timeout = scope.launch {
            delay(limit)
            silence()
            notifications.notify(NOTIFICATION_ID, notification(title, text, isRinging = false))
        }
    }

    fun stop() {
        silence()
        notifications.cancel(NOTIFICATION_ID)
    }

    private fun silence() {
        // Only cancel a vibration this started
        if (timeout?.isActive == true) context.vibrator().cancel()
        ringtone?.stop()
        ringtone = null
        audio.abandonAudioFocusRequest(focus)
        if (wakeLock.isHeld) wakeLock.release()
        // Last, because this may be running in it
        timeout?.cancel()
        timeout = null
    }

    private fun canShowNotification() = notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun notification(title: String, text: String, isRinging: Boolean): Notification {
        val stop = PendingIntent.getForegroundService(
            context, 0,
            Intent(context, AutomationService::class.java).setAction(AutomationService.ACTION_STOP_ALARM),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand_green))
            .setCategory(Notification.CATEGORY_ALARM)
            // Otherwise a lock screen that hides private content hides Stop too
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(isRinging)
            .setOnlyAlertOnce(!isRinging)
            .setContentIntent(stop)
            // Android 14+ lets the user swipe away ongoing notifications too
            .setDeleteIntent(stop)
            .apply { if (isRinging) addAction(Notification.Action.Builder(null, "Stop", stop).build()) }
            .build()
    }

    companion object {
        const val CHANNEL_ID = "alarms"
        private const val NOTIFICATION_ID = 2
        private const val MAX_MS = 5 * 60_000L
        private const val MAX_UNSTOPPABLE_MS = 20_000L
    }
}

fun Context.vibrator(): Vibrator =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getSystemService(VibratorManager::class.java).defaultVibrator
    else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
