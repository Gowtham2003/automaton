package com.gowthamg.pulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.gowthamg.pulse.Automation
import com.gowthamg.pulse.OfficialPlugins
import com.gowthamg.pulse.PulsePackage
import com.gowthamg.pulse.TriggerManager
import com.gowthamg.pulse.missingSettings
import java.util.UUID

private class Tab(val route: NavKey, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(AutomationsRoute, "Automations", Icons.Filled.Home),
    Tab(ExploreRoute, "Explore", Icons.Filled.Search),
    Tab(ActivityRoute, "Activity", Icons.AutoMirrored.Filled.List)
)

@Composable
fun PulseApp(
    triggerManager: TriggerManager,
    canScheduleExactAlarms: Boolean,
    onAllowExactAlarms: () -> Unit
) {
    val navigator = rememberNavigator(TABS.map { it.route })
    // Kept here because the Playground's own state is lost when it is closed
    var playgroundCode by rememberSaveable { mutableStateOf(SCRIPT_EXAMPLES.first().code) }
    var activityFilterId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val officialPlugins by produceState(emptyList<PulsePackage>()) { value = OfficialPlugins.load(context) }

    fun toggle(automation: Automation) {
        if (!automation.enabled && automation.missingSettings().isNotEmpty()) {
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
                        canScheduleExactAlarms = canScheduleExactAlarms,
                        onAllowExactAlarms = onAllowExactAlarms,
                        onToggle = ::toggle,
                        onOpen = { navigator.open(AutomationRoute(it.id)) },
                        onNewAutomation = { navigator.open(EditAutomationRoute(null)) },
                        onOpenPlayground = { navigator.open(PlaygroundRoute) },
                        onBrowsePlugins = { navigator.openInTab(ExploreRoute) }
                    )
                }
                entry<ExploreRoute> {
                    ExploreScreen(
                        officialPlugins = officialPlugins,
                        installedPluginIds = triggerManager.automations.mapNotNull { it.plugin?.id }.toSet(),
                        onOpen = { navigator.open(PluginRoute(it.info.id)) }
                    )
                }
                entry<PluginRoute> { route ->
                    val plugin = officialPlugins.firstOrNull { it.info.id == route.pluginId } ?: return@entry
                    val installed = triggerManager.automations.firstOrNull { it.plugin?.id == route.pluginId }
                    PluginScreen(
                        plugin = plugin,
                        isOfficial = true,
                        isInstalled = installed != null,
                        onInstall = {
                            val automation = plugin.toAutomation(official = true)
                            triggerManager.add(automation)
                            navigator.openInTab(
                                AutomationsRoute,
                                AutomationRoute(automation.id),
                                EditAutomationRoute(automation.id, isSetup = true)
                            )
                        },
                        onOpenInstalled = {
                            installed?.let { navigator.openInTab(AutomationsRoute, AutomationRoute(it.id)) }
                        },
                        onBack = navigator::goBack
                    )
                }
                entry<ActivityRoute> {
                    ActivityScreen(
                        runs = triggerManager.runLogs,
                        automationId = activityFilterId,
                        onSelectAutomation = { activityFilterId = it }
                    )
                }
                entry<AutomationRoute> { route ->
                    // Missing while saved automations are loading, and while the screen closes after a delete
                    val automation = triggerManager.automations.firstOrNull { it.id == route.id } ?: return@entry
                    AutomationScreen(
                        automation = automation,
                        runs = triggerManager.runLogs.filter { it.automationId == route.id },
                        isRunning = route.id in triggerManager.runningIds,
                        onToggle = { toggle(automation) },
                        onRunNow = { triggerManager.runNow(automation) },
                        onEdit = { navigator.open(EditAutomationRoute(route.id)) },
                        onDuplicate = {
                            // Keeps the permissions, so the copy stays restricted
                            val copy = automation.copy(
                                id = UUID.randomUUID().toString(),
                                name = "${automation.name} (copy)",
                                enabled = false,
                                plugin = null
                            )
                            triggerManager.add(copy)
                            navigator.goBack()
                            navigator.open(EditAutomationRoute(copy.id))
                        },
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
                entry<EditAutomationRoute> { route ->
                    val automation = triggerManager.automations.firstOrNull { it.id == route.id }
                    if (route.id != null && automation == null) return@entry  // still loading
                    EditAutomationScreen(
                        automation = automation,
                        newScript = if (route.fromPlayground) playgroundCode else DEFAULT_AUTOMATION_SCRIPT,
                        isSetup = route.isSetup,
                        onSave = { saved, secrets ->
                            triggerManager.save(saved, secrets)
                            if (route.fromPlayground) {
                                navigator.openInTab(AutomationsRoute, AutomationRoute(saved.id))
                            } else {
                                navigator.goBack()
                            }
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
internal fun EmptyMessage(title: String, message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
