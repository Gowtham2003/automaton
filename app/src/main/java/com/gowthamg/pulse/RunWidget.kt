package com.gowthamg.pulse

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProviders
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.ColorFilter
import com.gowthamg.pulse.ui.theme.DarkColors
import com.gowthamg.pulse.ui.theme.LightColors

private val WIDGET_COLORS: ColorProviders = ColorProviders(light = LightColors, dark = DarkColors)

/** The home screen widget: automations the user chose for it, each run by a tap. */
class RunWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val saved = RunStates.current.value ?: RunStates.load(context)
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val current by RunStates.current.collectAsState()
            val chosen = currentState<Preferences>()[KEY_AUTOMATIONS].orEmpty()
            GlanceTheme(WIDGET_COLORS) {
                WidgetContent(
                    states = (current ?: saved).filter { it.automationId in chosen },
                    onChoose = actionStartActivity(chooseIntent(context, widgetId))
                )
            }
        }
    }

    companion object {
        /** The ids of the automations a widget shows, in its own Glance state. */
        val KEY_AUTOMATIONS = stringSetPreferencesKey("automations")

        private fun chooseIntent(context: Context, widgetId: Int) = Intent(context, WidgetSetupActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            // Extras don't make intents different, so two widgets would open the same one
            .setData(Uri.parse("pulse:widget/$widgetId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

class RunWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RunWidget()
}

@Composable
private fun WidgetContent(states: List<RunState>, onChoose: Action) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.background)
            .cornerRadius(24.dp)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (states.isEmpty()) {
            ChooseText(onChoose)
        } else {
            LazyColumn(GlanceModifier.fillMaxSize()) {
                items(states, itemId = { it.automationId.hashCode().toLong() }) { RunRow(it) }
                item { ChooseText(onChoose) }
            }
        }
    }
}

@Composable
private fun ChooseText(onChoose: Action) {
    Text(
        "Choose automations",
        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 14.sp, textAlign = TextAlign.Center),
        modifier = GlanceModifier.fillMaxWidth().padding(12.dp).clickable(onChoose)
    )
}

@Composable
private fun RunRow(state: RunState) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val failed = state.status == null && state.lastRunFailed
    // Tapping one that is already running does nothing, which the service checks
    val onClick = if (state.canRun) {
        actionStartService(AutomationService.runIntent(context, state.automationId), isForegroundService = true)
    } else {
        actionStartActivity(Intent(context, MainActivity::class.java))
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(8.dp).clickable(onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(GlanceModifier.defaultWeight()) {
            Text(
                state.name,
                style = TextStyle(color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            Text(
                state.widgetText(context),
                style = TextStyle(color = if (failed) colors.error else colors.onSurfaceVariant, fontSize = 13.sp),
                maxLines = 1
            )
        }
        Box(
            modifier = GlanceModifier
                .size(40.dp)
                .cornerRadius(20.dp)
                .background(if (state.isRunning) colors.tertiaryContainer else colors.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Image(
                ImageProvider(if (state.isRunning) R.drawable.ic_notification else R.drawable.ic_play),
                contentDescription = if (state.canRun) "Run" else "Open Pulse",
                colorFilter = ColorFilter.tint(
                    if (state.isRunning) colors.onTertiaryContainer else colors.onPrimaryContainer
                ),
                modifier = GlanceModifier.size(24.dp)
            )
        }
    }
}

/** With the full date, since a widget isn't redrawn at midnight. */
private fun RunState.widgetText(context: Context): String = status ?: lastRanAt?.let {
    val time = DateUtils.formatDateTime(
        context, it,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or
            DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR
    )
    "${if (lastRunFailed) "Failed" else "Ran"} $time"
} ?: "Not run yet"
