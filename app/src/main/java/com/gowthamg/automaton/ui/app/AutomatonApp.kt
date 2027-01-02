package com.gowthamg.automaton.ui.app

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.gowthamg.automaton.Tiles
import com.gowthamg.automaton.access.awaitingSetup
import com.gowthamg.automaton.engine.TriggerManager
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.IDEAS
import com.gowthamg.automaton.model.duplicated
import com.gowthamg.automaton.model.freeTileSlot
import com.gowthamg.automaton.model.missingSetup
import com.gowthamg.automaton.model.undoing
import com.gowthamg.automaton.plugin.AutomatonPackage
import com.gowthamg.automaton.plugin.OfficialPlugins
import com.gowthamg.automaton.plugin.PluginImport
import com.gowthamg.automaton.plugin.updatedTo
import com.gowthamg.automaton.ui.action.LocalRoutines
import com.gowthamg.automaton.ui.activity.ActivityScreen
import com.gowthamg.automaton.ui.code.PlaygroundScreen
import com.gowthamg.automaton.ui.code.SCRIPT_EXAMPLES
import com.gowthamg.automaton.ui.common.AutomatonIcons
import com.gowthamg.automaton.ui.editor.EditAutomationScreen
import com.gowthamg.automaton.ui.editor.UndoDialog
import com.gowthamg.automaton.ui.plugin.ExploreScreen
import com.gowthamg.automaton.ui.plugin.ExportScreen
import com.gowthamg.automaton.ui.plugin.PluginScreen
import com.gowthamg.automaton.ui.routines.AutomationScreen
import com.gowthamg.automaton.ui.routines.AutomationsScreen
import com.gowthamg.automaton.ui.settings.BackupScreen
import com.gowthamg.automaton.ui.settings.DebugLogScreen
import com.gowthamg.automaton.ui.settings.SettingsScreen
import com.gowthamg.automaton.ui.settings.SetupScreen

private class Tab(val route: NavKey, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(AutomationsRoute, "Routines", AutomatonIcons.Bolt),
    Tab(ExploreRoute, "Explore", AutomatonIcons.Plugin),
    Tab(ActivityRoute, "Activity", AutomatonIcons.Activity)
)

@Composable
fun AutomatonApp(
    triggerManager: TriggerManager,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    isSetupDone: Boolean,
    onSetupDone: () -> Unit
) {
    val navigator = rememberNavigator(TABS.map { it.route })
    // Kept here because the Playground's own state is lost when it is closed
    var playgroundCode by rememberSaveable { mutableStateOf(SCRIPT_EXAMPLES.first().code) }
    var activityFilterId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val officialPlugins by produceState(emptyList<AutomatonPackage>()) { value = OfficialPlugins.load(context) }

    /** The automation that was just saved, if Automaton should offer to undo it. */
    var undoForId by rememberSaveable { mutableStateOf<String?>(null) }
    // The routines that need setup first, until it has been explained once
    val waiting = if (isSetupDone) emptyList() else triggerManager.automations.awaitingSetup(missingAccess)
    LaunchedEffect(waiting.isNotEmpty(), navigator.currentRoute) {
        // Only from these: a restore adds routines while Backup is still open, and then leaves for home
        val route = navigator.currentRoute
        if (waiting.isNotEmpty() && (route == AutomationsRoute || route is AutomationRoute)) navigator.open(SetupRoute)
    }
    // The offer to undo comes after setup, which stays open when everything on it has been allowed
    val isSettingUp = waiting.isNotEmpty() || navigator.currentRoute == SetupRoute
    triggerManager.automations.firstOrNull { it.id == undoForId && !isSettingUp }?.let { saved ->
        val undo = saved.undoing(triggerManager.automations) ?: return@let
        UndoDialog(
            name = saved.name,
            undo = undo,
            onAdd = { undoForId = null; triggerManager.add(it) },
            onDismiss = { undoForId = null }
        )
    }

    fun toggle(automation: Automation) {
        if (!automation.enabled && automation.missingSetup().isNotEmpty()) {
            navigator.open(EditAutomationRoute(automation.id))
        } else {
            triggerManager.update(automation.copy(enabled = !automation.enabled))
        }
    }

    Scaffold(
        // Each screen has its own Scaffold, which handles the insets
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            if (TABS.any { it.route == navigator.currentRoute }) {
                NavigationBar {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.route == navigator.currentTab,
                            onClick = { navigator.selectTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavDisplay(
            entries = navigator.entries(entryProvider {
                entry<AutomationsRoute> {
                    AutomationsScreen(
                        triggerManager = triggerManager,
                        missingAccess = missingAccess,
                        onAllow = onAllow,
                        onToggle = ::toggle,
                        onOpen = { navigator.open(AutomationRoute(it.id)) },
                        onNewAutomation = { navigator.open(EditAutomationRoute(null)) },
                        onIdea = { navigator.open(EditAutomationRoute(null, idea = it.name)) },
                        onOpenPlayground = { navigator.open(PlaygroundRoute) },
                        onBrowsePlugins = { navigator.openInTab(ExploreRoute) },
                        onRestore = { navigator.open(BackupRoute) },
                        onSettings = { navigator.open(SettingsRoute) }
                    )
                }
                entry<ExploreRoute> {
                    ExploreScreen(
                        officialPlugins = officialPlugins,
                        installedVersions = triggerManager.automations.mapNotNull { it.plugin }
                            .associate { it.id to it.version },
                        onOpen = { navigator.open(PluginRoute(it.info.id)) },
                        onImported = { navigator.open(ImportRoute(System.currentTimeMillis())) }
                    )
                }
                entry<PluginRoute> { route ->
                    val plugin = officialPlugins.firstOrNull { it.info.id == route.pluginId } ?: return@entry
                    PluginPage(plugin, isOfficial = true, problem = null, triggerManager, navigator)
                }
                entry<ImportRoute> { route ->
                    val imported by produceState<AutomatonPackage?>(null, route) { value = PluginImport.pending(context) }
                    val plugin = imported ?: return@entry
                    PluginPage(
                        plugin,
                        isOfficial = false,
                        // Otherwise it would pass for the official one in Explore, or replace it
                        problem = "This can't be installed: it uses the ID of an official plugin."
                            .takeIf { officialPlugins.any { it.info.id == plugin.info.id } },
                        triggerManager,
                        navigator
                    )
                }
                entry<ExportRoute> { route ->
                    val automation = triggerManager.automations.firstOrNull { it.id == route.id } ?: return@entry
                    ExportScreen(
                        automation = automation,
                        onExported = { info ->
                            triggerManager.update(automation.copy(exportedAs = info))
                            navigator.goBack()
                        },
                        onBack = navigator::goBack
                    )
                }
                entry<ActivityRoute> {
                    ActivityScreen(
                        runs = triggerManager.runLogs,
                        automationId = activityFilterId,
                        onSelectAutomation = { activityFilterId = it },
                        existingIds = triggerManager.automations.map { it.id }.toSet(),
                        onOpenAutomation = { navigator.openInTab(AutomationsRoute, AutomationRoute(it)) }
                    )
                }
                entry<AutomationRoute> { route ->
                    // Missing while saved automations are loading, and while the screen closes after a delete
                    val automation = triggerManager.automations.firstOrNull { it.id == route.id } ?: return@entry
                    CompositionLocalProvider(LocalRoutines provides triggerManager.automations) {
                        AutomationScreen(
                            automation = automation,
                            runs = triggerManager.runLogs.filter { it.automationId == route.id },
                            isRunning = route.id in triggerManager.runningIds,
                            skip = triggerManager.skips[route.id],
                            missingAccess = missingAccess,
                            onAllow = onAllow,
                            hasFreeTile = freeTileSlot(triggerManager.automations) != null,
                            onAddTile = {
                                val slot = triggerManager.addTile(automation)
                                if (slot != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Tiles.requestAdd(context, slot, automation.name)
                                }
                            },
                            onRemoveTile = { triggerManager.removeTile(automation) },
                            onToggle = { toggle(automation) },
                            onOpensWithoutTap = { triggerManager.update(automation.copy(opensWithoutTap = it)) },
                            onRunNow = { triggerManager.runNow(automation) },
                            onEdit = { navigator.open(EditAutomationRoute(route.id)) },
                            onDuplicate = {
                                val copy = automation.duplicated()
                                triggerManager.add(copy)
                                navigator.goBack()
                                navigator.open(EditAutomationRoute(copy.id))
                            },
                            onExport = { navigator.open(ExportRoute(route.id)) },
                            onDelete = {
                                triggerManager.remove(route.id)
                                navigator.goBack()
                            },
                            onShowAllRuns = {
                                activityFilterId = route.id
                                navigator.selectTab(ActivityRoute)
                            },
                            onBack = navigator::goBack
                        )
                    }
                }
                entry<EditAutomationRoute> { route ->
                    val automation = triggerManager.automations.firstOrNull { it.id == route.id }
                    if (route.id != null && automation == null) return@entry  // still loading
                    CompositionLocalProvider(LocalRoutines provides triggerManager.automations.filter { it.id != route.id }) {
                        EditAutomationScreen(
                            automation = automation,
                            newScript = if (route.fromPlayground) playgroundCode else null,
                            isSetup = route.isSetup,
                            newIdea = IDEAS.firstOrNull { it.name == route.idea },
                            missingAccess = missingAccess,
                            onAllow = onAllow,
                            onTry = triggerManager::tryActions,
                            syntaxProblem = triggerManager::syntaxProblem,
                            onSave = { saved, secrets ->
                                triggerManager.save(saved, secrets)
                                // Not again after a small change, such as the name
                                val isNew = saved.actions != automation?.actions || saved.triggers != automation?.triggers
                                undoForId = saved.id.takeIf { isNew }
                                if (route.fromPlayground) {
                                    navigator.openInTab(AutomationsRoute, AutomationRoute(saved.id))
                                } else {
                                    navigator.goBack()
                                }
                            },
                            onBack = navigator::goBack
                        )
                    }
                }
                entry<SetupRoute> {
                    fun done() {
                        // A second tap while the screen is leaving must not close the one underneath
                        if (navigator.currentRoute != SetupRoute) return
                        onSetupDone()
                        navigator.goBack()
                    }
                    BackHandler { done() }
                    // Also the routines it was opened for once everything is allowed, so the text stays
                    val routines = triggerManager.automations.awaitingSetup(setOf(Access.BACKGROUND))
                    SetupScreen(routines, missingAccess, onAllow = onAllow, onDone = ::done)
                }
                entry<SettingsRoute> {
                    SettingsScreen(
                        onBackup = { navigator.open(BackupRoute) },
                        onDebugLog = { navigator.open(DebugLogRoute) },
                        onBack = navigator::goBack
                    )
                }
                entry<DebugLogRoute> {
                    DebugLogScreen(onBack = navigator::goBack)
                }
                entry<BackupRoute> {
                    BackupScreen(
                        triggerManager = triggerManager,
                        onRestored = {
                            navigator.goBack()
                            navigator.openInTab(AutomationsRoute)
                        },
                        onBack = navigator::goBack
                    )
                }
                entry<PlaygroundRoute> {
                    PlaygroundScreen(
                        code = playgroundCode,
                        onCodeChange = { playgroundCode = it },
                        output = triggerManager.playgroundOutput,
                        isRunning = triggerManager.isPlaygroundRunning,
                        onRun = { triggerManager.runInPlayground(playgroundCode) },
                        onSaveAsAutomation = { navigator.open(EditAutomationRoute(null, fromPlayground = true)) },
                        onBack = navigator::goBack
                    )
                }
            }),
            onBack = navigator::goBack,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        )
    }
}

@Composable
private fun PluginPage(
    plugin: AutomatonPackage,
    isOfficial: Boolean,
    problem: String?,
    triggerManager: TriggerManager,
    navigator: Navigator
) {
    val installed = triggerManager.automations.firstOrNull { it.plugin?.id == plugin.info.id }

    fun openAutomation(id: String, vararg then: NavKey) {
        // An imported file is done with; an official plugin's page stays open in Explore
        if (!isOfficial) navigator.goBack()
        navigator.openInTab(AutomationsRoute, AutomationRoute(id), *then)
    }

    PluginScreen(
        plugin = plugin,
        isOfficial = isOfficial,
        installed = installed,
        problem = problem,
        onInstall = {
            val automation = plugin.toAutomation(isOfficial)
            triggerManager.add(automation)
            openAutomation(automation.id, EditAutomationRoute(automation.id, isSetup = true))
        },
        onUpdate = {
            installed?.let {
                triggerManager.update(it.updatedTo(plugin))
                openAutomation(it.id)
            }
        },
        onOpenInstalled = { installed?.let { openAutomation(it.id) } },
        onBack = navigator::goBack
    )
}
