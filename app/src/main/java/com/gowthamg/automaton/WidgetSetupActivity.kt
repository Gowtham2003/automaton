package com.gowthamg.automaton

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.store.AutomationStore
import com.gowthamg.automaton.ui.routines.WidgetSetupScreen
import com.gowthamg.automaton.ui.theme.AutomatonTheme
import kotlinx.coroutines.launch

/** Chooses a widget's automations. The launcher opens it when a widget is added, and the widget itself later. */
class WidgetSetupActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Leaving without saving cancels adding the widget
        setResult(RESULT_CANCELED)

        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        )
        // Other apps can open this activity, so check that the widget is ours
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider
        val widget = provider?.takeIf { it.packageName == packageName }?.let { AutomationWidget.ofReceiver(it.className) }
        if (widget == null) {
            finish()
            return
        }

        enableEdgeToEdge()
        lifecycleScope.launch {
            val automations = AutomationStore(this@WidgetSetupActivity).load()
            val glanceId = GlanceAppWidgetManager(this@WidgetSetupActivity).getGlanceIdBy(widgetId)
            val saved = getAppWidgetState(this@WidgetSetupActivity, PreferencesGlanceStateDefinition, glanceId)
                .let { prefs: Preferences -> prefs[AutomationWidget.KEY_AUTOMATIONS] }
            // A new widget suggests those that only run when started by hand
            val chosen = saved ?: automations.filter { Trigger.Manual in it.triggers }.map { it.id }
                .take(if (widget.isSingle) 1 else automations.size).toSet()

            setContent {
                AutomatonTheme {
                    WidgetSetupScreen(
                        automations = automations,
                        initial = chosen,
                        isSingle = widget.isSingle,
                        onSave = { save(widget, widgetId, it) },
                        onBack = ::finish
                    )
                }
            }
        }
    }

    private fun save(widget: AutomationWidget, widgetId: Int, chosen: Set<String>) {
        lifecycleScope.launch {
            val context = this@WidgetSetupActivity
            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
            updateAppWidgetState(context, glanceId) { it[AutomationWidget.KEY_AUTOMATIONS] = chosen }
            widget.update(context, glanceId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}
