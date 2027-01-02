package com.gowthamg.automaton

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import com.gowthamg.automaton.engine.PutBack
import com.gowthamg.automaton.engine.record
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.log.skipText
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Skip
import com.gowthamg.automaton.model.SkipReason
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.startDue
import com.gowthamg.automaton.phone.AndroidPhoneStates
import com.gowthamg.automaton.store.AutomationStore
import com.gowthamg.automaton.store.HeldStore
import com.gowthamg.automaton.store.RunLogStore
import com.gowthamg.automaton.store.SkipStore
import com.gowthamg.automaton.store.startKey
import com.gowthamg.automaton.triggers.Alarms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(AutomationService.EXTRA_AUTOMATION_ID) ?: return
        // The service may not have run since the process started
        Logs.init(context)
        try {
            context.startForegroundService(
                Intent(context, AutomationService::class.java).apply {
                    action = AutomationService.ACTION_FIRE_DAILY_TIME
                    putExtra(AutomationService.EXTRA_AUTOMATION_ID, id)
                }
            )
        } catch (e: IllegalStateException) {
            // Android 12+ refuses this for an inexact alarm if Automaton was stopped and isn't exempt from
            // battery optimisation. This run is lost, but without a next alarm all later ones would be too.
            Log.w("Automaton", "Couldn't start for an alarm", e)
            Logs.get()?.add(id, "alarm", "couldn't start")
            scheduleNext(context.applicationContext, id)
        }
    }

    private suspend fun putBackDue(context: Context, automation: Automation, over: List<Trigger>) {
        if (over.isEmpty()) return
        val putBack = PutBack(HeldStore(context), AndroidPhoneStates(context), System::currentTimeMillis, {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        })
        val report = putBack.endDue(automation.id, over.map(::startKey)) ?: return
        report.record(automation.id, automation.name, System.currentTimeMillis())?.let {
            RunLogStore(context).append(it)
        }
    }

    private fun scheduleNext(context: Context, id: String) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                AutomationStore(context).load().firstOrNull { it.id == id }?.let { automation ->
                    val alarms = Alarms(context)
                    val now = System.currentTimeMillis()
                    val due = alarms.timeSet(id) ?: now
                    // No other alarm comes for an end, so it is done from here
                    putBackDue(context, automation, alarms.ends(automation).filter { it.second <= now }.map { it.first })
                    alarms.schedule(automation)
                    startDue(automation.triggers, due, now)?.let {
                        SkipStore(context).set(id, Skip(now, it.displayName, SkipReason.NotStarted))
                        Logs.get()?.add(id, "skip", skipText(SkipReason.NotStarted))
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
