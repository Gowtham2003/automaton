package com.gowthamg.automaton.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavKeySerializer
import kotlinx.serialization.Serializable

@Serializable
data object AutomationsRoute : NavKey

@Serializable
data object ExploreRoute : NavKey

@Serializable
data object ActivityRoute : NavKey

@Serializable
data object PlaygroundRoute : NavKey

@Serializable
data object BackupRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object DebugLogRoute : NavKey

/** Explains, once, what Android will ask. */
@Serializable
data object SetupRoute : NavKey

@Serializable
data class AutomationRoute(val id: String) : NavKey

/**
 * A null [id] creates a new automation, with the Playground's code if [fromPlayground].
 * [isSetup] is for a plugin that was just installed.
 */
@Serializable
data class EditAutomationRoute(
    val id: String?,
    val isSetup: Boolean = false,
    val fromPlayground: Boolean = false,
    /** The name of the idea a new automation starts from. */
    val idea: String? = null
) : NavKey

/** An official plugin, by its manifest id. */
@Serializable
data class PluginRoute(val pluginId: String) : NavKey

/** The plugin last read by PluginImport. [importedAt] tells one import from the next. */
@Serializable
data class ImportRoute(val importedAt: Long) : NavKey

/** Exports the automation with this [id] as a plugin. */
@Serializable
data class ExportRoute(val id: String) : NavKey

/**
 * Each tab has its own back stack, which it keeps while another tab is shown. Going back from a
 * tab's first screen leads to [startTab], and from there out of the app.
 */
class Navigator(
    private val startTab: NavKey,
    currentTab: MutableState<NavKey>,
    private val stacks: Map<NavKey, NavBackStack<NavKey>>
) {
    var currentTab by currentTab
        private set

    val currentRoute: NavKey get() = stacks.getValue(currentTab).last()

    fun selectTab(tab: NavKey) {
        if (tab == currentTab) {
            // Tapping the current tab returns to its first screen
            val stack = stacks.getValue(tab)
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
        } else {
            currentTab = tab
        }
    }

    fun open(route: NavKey) {
        // A quick double tap must not open the screen twice
        if (route != currentRoute) stacks.getValue(currentTab).add(route)
    }

    /** Switches to [tab] with [routes] opened from its first screen. */
    fun openInTab(tab: NavKey, vararg routes: NavKey) {
        val stack = stacks.getValue(tab)
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        stack.addAll(routes)
        currentTab = tab
    }

    fun goBack() {
        val stack = stacks.getValue(currentTab)
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else currentTab = startTab
    }

    @Composable
    fun entries(entryProvider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
        // Decorate every stack, so that hidden tabs keep their state
        val entries = stacks.mapValues { (_, stack) ->
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator<NavKey>()),
                entryProvider = entryProvider
            )
        }
        return setOf(startTab, currentTab).flatMap { entries.getValue(it) }
    }
}

/** [tabs] must stay the same; the first one is the start tab. */
@Composable
fun rememberNavigator(tabs: List<NavKey>): Navigator {
    val currentTab = rememberSerializable(stateSerializer = NavKeySerializer<NavKey>()) { mutableStateOf(tabs.first()) }
    val stacks = tabs.associateWith { rememberNavBackStack(it) }
    return remember { Navigator(tabs.first(), currentTab, stacks) }
}
