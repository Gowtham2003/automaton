package com.gowthamg.automaton

import android.app.ActivityManager
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.gowthamg.automaton.store.BootStarts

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
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && !wasStopped(context)) BootStarts(context).started()
        context.startForegroundService(Intent(context, AutomationService::class.java).setAction(action))
    }

    /**
     * Android 15+ sends BOOT_COMPLETED to a force-stopped app only once something starts it, such as the user
     * opening it. That isn't a start after the restart.
     */
    private fun wasStopped(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
        context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessStartReasons(1).firstOrNull()?.wasForceStopped() == true
}
