package com.gowthamg.automaton

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restarts the service, or re-syncs its alarms, after system events that would otherwise break them. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = when (intent.action) {
            // BOOT_COMPLETED is delivered after the user first unlocks post-boot, so
            // credential-protected storage (DataStore) is available. LOCKED_BOOT_COMPLETED
            // is the pre-unlock variant.
            Intent.ACTION_BOOT_COMPLETED -> AutomationService.ACTION_PHONE_STARTED
            Intent.ACTION_MY_PACKAGE_REPLACED,
            // Alarms are set for an absolute instant, so the wall-clock time they stand for moves
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> AutomationService.ACTION_RESYNC_ALARMS
            else -> return
        }
        context.startForegroundService(Intent(context, AutomationService::class.java).setAction(action))
    }
}
