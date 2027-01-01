package com.gowthamg.automaton

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.annotation.RequiresApi
import com.gowthamg.automaton.engine.RunState
import com.gowthamg.automaton.engine.RunStates
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.TILE_SLOTS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

val RunState.tileSubtitle get() = status ?: if (lastRunFailed) "Last run failed" else "Tap to run"

/** The first tile not in use, or null if there are none left. */
fun freeTileSlot(automations: List<Automation>): Int? =
    Tiles.SLOTS.firstOrNull { slot -> automations.none { it.tileSlot == slot } }

/** Makes a [component] that is disabled in the manifest available, or not, to the rest of the phone. */
fun PackageManager.offerComponent(component: ComponentName, offered: Boolean) {
    val state = if (offered) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    if (getComponentEnabledSetting(component) != state) {
        setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
    }
}

/** Android needs every tile declared in the manifest, so there is a fixed number that automations are assigned to. */
object Tiles {
    private val SERVICES = listOf(
        TileService1::class.java, TileService2::class.java, TileService3::class.java,
        TileService4::class.java, TileService5::class.java
    )
    val SLOTS = TILE_SLOTS

    /** The tile's name in the manifest, which Android shows until the tile has been added. */
    fun label(slot: Int) = "Automaton $slot"

    /** Offers only the tiles in use when the user edits Quick Settings. */
    fun enableOnly(context: Context, slots: Set<Int>) {
        SLOTS.forEach { context.packageManager.offerComponent(component(context, it), it in slots) }
    }

    /** Asks the user to add the tile. Android ignores this if they have refused it several times. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun requestAdd(context: Context, slot: Int, name: String) {
        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            component(context, slot),
            name,
            Icon.createWithResource(context, R.drawable.ic_notification),
            context.mainExecutor
        ) { result -> Log.i("Automaton", "Request to add tile $slot: $result") }
    }

    private fun component(context: Context, slot: Int) = ComponentName(context, SERVICES[slot - 1])
}

/** Runs the automation assigned to [slot] when tapped. */
abstract class AutomationTileService(private val slot: Int) : TileService() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var updates: Job? = null

    override fun onStartListening() {
        updates?.cancel()
        updates = scope.launch {
            RunStates.current.collect { show(find(it)) }
        }
    }

    override fun onStopListening() {
        updates?.cancel()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        scope.launch {
            val state = find(RunStates.current.value)
            when {
                state == null || !state.canRun -> openApp()
                state.isRunning -> {}
                // Scripts can use saved secrets, so don't let anyone run them from the lock screen
                isSecure -> unlockAndRun { run(state.automationId) }
                else -> run(state.automationId)
            }
        }
    }

    private suspend fun find(states: List<RunState>?): RunState? =
        (states ?: RunStates.load(this)).firstOrNull { it.tileSlot == slot }

    private fun show(state: RunState?) {
        val tile = qsTile ?: return
        tile.label = state?.name ?: Tiles.label(slot)
        tile.subtitle = state?.tileSubtitle ?: "Not in use"
        tile.state = if (state?.isRunning == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private fun run(automationId: String) {
        try {
            startForegroundService(AutomationService.runIntent(this, automationId))
        } catch (e: IllegalStateException) {
            // Android 12+ can refuse to start the service from the background; opening the app starts it
            Log.w("Automaton", "Couldn't run from a tile", e)
            openApp()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

class TileService1 : AutomationTileService(1)
class TileService2 : AutomationTileService(2)
class TileService3 : AutomationTileService(3)
class TileService4 : AutomationTileService(4)
class TileService5 : AutomationTileService(5)
