package com.gowthamg.pulse

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // BOOT_COMPLETED is delivered after the user first unlocks post-boot, so
        // credential-protected storage (DataStore) is available. LOCKED_BOOT_COMPLETED
        // is the pre-unlock variant.
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            context.startForegroundService(Intent(context, AutomationService::class.java))
        }
    }
}
