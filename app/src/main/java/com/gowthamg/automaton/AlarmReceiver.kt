package com.gowthamg.automaton

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(AutomationService.EXTRA_AUTOMATION_ID) ?: return
        context.startForegroundService(
            Intent(context, AutomationService::class.java).apply {
                action = AutomationService.ACTION_FIRE_DAILY_TIME
                putExtra(AutomationService.EXTRA_AUTOMATION_ID, id)
            }
        )
    }
}
