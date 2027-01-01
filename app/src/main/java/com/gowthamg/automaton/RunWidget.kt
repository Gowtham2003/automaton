package com.gowthamg.automaton

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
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
import com.gowthamg.automaton.engine.RunState
import com.gowthamg.automaton.engine.RunStates
import com.gowthamg.automaton.engine.runButtonDescription
import com.gowthamg.automaton.ui.theme.DarkColors
import com.gowthamg.automaton.ui.theme.LightColors
import com.gowthamg.automaton.ui.theme.ThemeChoice

private val WIDGET_COLORS: ColorProviders = ColorProviders(light = LightColors, dark = DarkColors)

/** Glance's own colours are the wallpaper's, and follow it without an update of the widget. */
@Composable
private fun widgetColors(context: Context): ColorProviders {
    val useWallpaper by ThemeChoice.wallpaperColours(context).collectAsState()
    return if (useWallpaper) GlanceTheme.colors else WIDGET_COLORS
}

/** A home screen widget with automations the user chose for it, each run by a tap. */
sealed class AutomationWidget : GlanceAppWidget() {

    /** Whether it shows one automation rather than a list. */
    abstract val isSingle: Boolean

    /** The examples shown in the widget picker, which never names the user's own routines. */
    protected open val examples: List<RunState> get() = listOf(example("Lights off", "Tap to run"))

    /** [states] is empty if nothing was chosen or it has been deleted since. */
    @Composable
    protected abstract fun Content(states: List<RunState>, onChoose: Action)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val saved = RunStates.current.value ?: RunStates.load(context)
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val current by RunStates.current.collectAsState()
            val chosen = currentState<Preferences>()[KEY_AUTOMATIONS].orEmpty()
            GlanceTheme(widgetColors(context)) {
                Content(
                    states = (current ?: saved).filter { it.automationId in chosen },
                    onChoose = actionStartActivity(chooseIntent(context, widgetId))
                )
            }
        }
    }

    /** For the widget picker of Android 15 and higher. Older versions use the layouts in the XML. */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            GlanceTheme(WIDGET_COLORS) {
                Content(examples, onChoose = actionStartActivity(Intent(context, MainActivity::class.java)))
            }
        }
    }

    protected fun example(name: String, text: String?) = RunState(
        automationId = name, name = name, tileSlot = null, isEnabled = true, needsSetup = false,
        isRunning = false, lastRanAt = null, lastRunFailed = false, customText = text
    )

    companion object {
        /** Publishes the previews again after an update, and if the phone has lost them in a restart. */
        @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
        suspend fun publishPreviews(context: Context) {
            val saved = context.getSharedPreferences("widget_previews", Context.MODE_PRIVATE)
            val updatedAt = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            val published = AppWidgetManager.getInstance(context)
                .getInstalledProvidersForPackage(context.packageName, null)
                .all { it.generatedPreviewCategories != 0 }
            if (published && saved.getLong("updatedAt", 0) == updatedAt) return

            val manager = GlanceAppWidgetManager(context)
            // Android allows about two an hour, so one that is refused waits for a later start
            val results = listOf(RunWidgetReceiver::class, RunRowWidgetReceiver::class, RunButtonWidgetReceiver::class)
                .map { manager.setWidgetPreviews(it) }
            if (results.all { it == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS }) {
                saved.edit().putLong("updatedAt", updatedAt).apply()
            }
        }

        /** The ids of the automations a widget shows, in its own Glance state. */
        val KEY_AUTOMATIONS = stringSetPreferencesKey("automations")

        /** By receiver, since Android offers each receiver as a widget of its own. Lazy because these are subclasses. */
        private val ALL by lazy {
            mapOf(
                RunWidgetReceiver::class.java.name to RunWidget(),
                RunRowWidgetReceiver::class.java.name to RunRowWidget(),
                RunButtonWidgetReceiver::class.java.name to RunButtonWidget()
            )
        }

        fun ofReceiver(className: String): AutomationWidget? = ALL[className]

        suspend fun updateAll(context: Context) = ALL.values.forEach { it.updateAll(context) }

        private fun chooseIntent(context: Context, widgetId: Int) = Intent(context, WidgetSetupActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            // Extras don't make intents different, so two widgets would open the same one
            .setData(Uri.parse("automaton:widget/$widgetId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

/** A list of automations. */
class RunWidget : AutomationWidget() {
    override val isSingle = false
    override val previewSizeMode = SizeMode.Responsive(setOf(DpSize(250.dp, 200.dp)))
    override val examples
        get() = listOf(
            example("Lights off", "Tap to run"),
            example("Morning briefing", "Rain after 4 pm")
        )

    @Composable
    override fun Content(states: List<RunState>, onChoose: Action) = WidgetCard(8.dp) {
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

/** One automation with its last result. */
class RunRowWidget : AutomationWidget() {
    override val isSingle = true

    // It can be made wider, which leaves room for more
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = SizeMode.Responsive(setOf(DpSize(220.dp, 64.dp)))

    @Composable
    override fun Content(states: List<RunState>, onChoose: Action) = WidgetCard(4.dp) {
        states.firstOrNull()?.let { RunRow(it, isNarrow = LocalSize.current.width < FULL_MIN_WIDTH) }
            ?: ChooseText(onChoose)
    }

    private companion object {
        val FULL_MIN_WIDTH = 200.dp
    }
}

/** One automation as a button the size of an app icon. */
class RunButtonWidget : AutomationWidget() {
    override val isSingle = true

    // One cell is too low for the name in some launchers
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = SizeMode.Responsive(setOf(DpSize(80.dp, 80.dp)))

    // The button shows a script's text instead of the name, so the example has none
    override val examples get() = listOf(example("Lights off", null))

    @Composable
    override fun Content(states: List<RunState>, onChoose: Action) = WidgetCard(4.dp) {
        val state = states.firstOrNull()
        if (state == null) {
            ChooseText(onChoose, "Choose")
            return@WidgetCard
        }
        Column(
            modifier = GlanceModifier.fillMaxSize().clickable(runAction(LocalContext.current, state)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // There is no room for the result, so the button shows a failure
            RunButton(state, showFailure = true)
            val height = LocalSize.current.height
            if (height >= NAME_MIN_HEIGHT) {
                Text(
                    // The user chose the automation, so its own text says more than its name
                    state.liveText ?: state.name,
                    style = TextStyle(
                        color = GlanceTheme.colors.onBackground, fontSize = 12.sp, textAlign = TextAlign.Center
                    ),
                    maxLines = if (height >= LONG_NAME_MIN_HEIGHT) 2 else 1,
                    modifier = GlanceModifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }
    }

    private companion object {
        val NAME_MIN_HEIGHT = 72.dp
        val LONG_NAME_MIN_HEIGHT = 86.dp
    }
}

class RunWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RunWidget()
}

class RunRowWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RunRowWidget()
}

class RunButtonWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RunButtonWidget()
}

@Composable
private fun WidgetCard(padding: Dp, content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.background)
            .cornerRadius(24.dp)
            .padding(padding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun ChooseText(onChoose: Action, text: String = "Choose routines") {
    Text(
        text,
        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 14.sp, textAlign = TextAlign.Center),
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 12.dp).clickable(onChoose)
    )
}

/** Tapping one that is already running does nothing, which the service checks. */
private fun runAction(context: Context, state: RunState): Action = if (state.canRun) {
    actionStartService(AutomationService.runIntent(context, state.automationId), isForegroundService = true)
} else {
    actionStartActivity(Intent(context, MainActivity::class.java))
}

/**
 * If it [isNarrow], a long name gets a second line and the last run is shown without its time.
 * Text from the script gets the second line instead.
 */
@Composable
private fun RunRow(state: RunState, isNarrow: Boolean = false) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val failed = state.status == null && state.lastRunFailed
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(8.dp).clickable(runAction(context, state)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(GlanceModifier.defaultWeight().padding(end = 4.dp)) {
            Text(
                state.name,
                style = TextStyle(
                    color = colors.onBackground,
                    fontSize = if (isNarrow) 15.sp else 16.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = if (isNarrow && state.liveText == null) 2 else 1
            )
            Text(
                state.widgetText(context, withTime = !isNarrow),
                style = TextStyle(
                    color = if (failed) WIDGET_COLORS.error else colors.onSurfaceVariant,
                    fontSize = if (isNarrow) 12.sp else 13.sp
                ),
                maxLines = if (isNarrow && state.liveText != null) 2 else 1
            )
        }
        RunButton(state)
    }
}

/** Only looks like a button: what contains it handles the tap. */
@Composable
private fun RunButton(state: RunState, showFailure: Boolean = false) {
    val colors = GlanceTheme.colors
    val (container, content) = when {
        state.isRunning -> colors.tertiaryContainer to colors.onTertiaryContainer
        !state.canRun -> colors.surfaceVariant to colors.onSurfaceVariant
        showFailure && state.lastRunFailed -> WIDGET_COLORS.errorContainer to WIDGET_COLORS.onErrorContainer
        else -> colors.primaryContainer to colors.onPrimaryContainer
    }
    Box(
        modifier = GlanceModifier.size(40.dp).cornerRadius(20.dp).background(container),
        contentAlignment = Alignment.Center
    ) {
        Image(
            ImageProvider(if (state.isRunning) R.drawable.ic_notification else R.drawable.ic_play),
            contentDescription = runButtonDescription(state.name, state.canRun, showFailure && state.lastRunFailed),
            colorFilter = ColorFilter.tint(content),
            modifier = GlanceModifier.size(24.dp)
        )
    }
}

/** With the date, since a widget isn't redrawn at midnight. */
private fun RunState.widgetText(context: Context, withTime: Boolean): String = status ?: liveText ?: lastRanAt?.let {
    val time = DateUtils.formatDateTime(
        context, it,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR or
            if (withTime) DateUtils.FORMAT_SHOW_TIME else 0
    )
    "${if (lastRunFailed) "Failed" else "Ran"} $time"
} ?: "Not run yet"
