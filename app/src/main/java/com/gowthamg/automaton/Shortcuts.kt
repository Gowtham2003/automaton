package com.gowthamg.automaton

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Bundle
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.missingSettings

/** Those to show on a long press of the app icon: the first few that the user starts by hand and that can run. */
fun shortcutAutomations(automations: List<Automation>, max: Int = Shortcuts.MAX): List<Automation> =
    automations.filter { it.enabled && Trigger.Manual in it.triggers && it.missingSettings().isEmpty() }.take(max)

/** App icon shortcuts. The user can also drag one to the home screen, where it stays (pinned) until they remove it. */
object Shortcuts {
    /** Launchers don't show more than this. */
    const val MAX = 4

    fun sync(context: Context, automations: List<Automation>) {
        val manager = context.getSystemService(ShortcutManager::class.java)
        val max = minOf(MAX, manager.maxShortcutCountPerActivity)
        manager.dynamicShortcuts = shortcutAutomations(automations, max)
            .mapIndexed { rank, automation -> shortcut(context, automation, rank) }

        val pinned = manager.pinnedShortcuts.filter { it.isEnabled }.map { it.id }
        val (existing, deleted) = pinned.partition { id -> automations.any { it.id == id } }
        // They may have been renamed
        if (existing.isNotEmpty()) {
            manager.updateShortcuts(automations.filter { it.id in existing }.map { shortcut(context, it) })
        }
        if (deleted.isNotEmpty()) manager.disableShortcuts(deleted, "This routine was deleted")
    }

    private fun shortcut(context: Context, automation: Automation, rank: Int = 0): ShortcutInfo =
        ShortcutInfo.Builder(context, automation.id)
            .setShortLabel(automation.name)
            .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut))
            .setRank(rank)
            .setIntent(
                Intent(context, ShortcutActivity::class.java)
                    .setAction(AutomationService.ACTION_RUN)
                    .putExtra(AutomationService.EXTRA_AUTOMATION_ID, automation.id)
            )
            .build()
}

/**
 * Shortcuts can only open activities, so this passes the run on to the service without showing
 * anything. It isn't exported: launchers open shortcuts as Automaton, and other apps can't run automations.
 */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getStringExtra(AutomationService.EXTRA_AUTOMATION_ID)?.let {
            startForegroundService(AutomationService.runIntent(this, it))
        }
        finish()
    }
}
