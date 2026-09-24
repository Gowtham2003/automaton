package com.gowthamg.pulse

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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What a Quick Settings tile shows. */
data class TileState(
    val automationId: String,
    val name: String,
    /** Turned on and set up, so a tap can run it. */
    val canRun: Boolean,
    val isRunning: Boolean,
    val subtitle: String
)

fun tileStates(
    automations: List<Automation>,
    runningIds: Collection<String> = emptyList(),
    runs: List<RunRecord> = emptyList()
): Map<Int, TileState> = automations.filter { it.tileSlot != null }.associate { automation ->
    val isRunning = automation.id in runningIds
    val needsSetup = automation.missingSettings().isNotEmpty()
    automation.tileSlot!! to TileState(
        automationId = automation.id,
        name = automation.name,
        canRun = automation.enabled && !needsSetup,
        isRunning = isRunning,
        subtitle = when {
            isRunning -> "Running…"
            needsSetup -> "Needs setup"
            !automation.enabled -> "Off"
            runs.firstOrNull { it.automationId == automation.id }?.success == false -> "Last run failed"
            else -> "Tap to run"
        }
    )
}

/** The first tile not in use, or null if there are none left. */
fun freeTileSlot(automations: List<Automation>): Int? =
    Tiles.SLOTS.firstOrNull { slot -> automations.none { it.tileSlot == slot } }

/** Android needs every tile declared in the manifest, so there is a fixed number that automations are assigned to. */
object Tiles {
    private val SERVICES = listOf(
        TileService1::class.java, TileService2::class.java, TileService3::class.java,
        TileService4::class.java, TileService5::class.java
    )
    val SLOTS = 1..SERVICES.size

    /** By slot; set by [TriggerManager]. Null while it isn't running or is still loading. */
    val states = MutableStateFlow<Map<Int, TileState>?>(null)

    /** The tile's name in the manifest, which Android shows until the tile has been added. */
    fun label(slot: Int) = "Pulse $slot"

    /** Offers only the tiles in use when the user edits Quick Settings. */
    fun enableOnly(context: Context, slots: Set<Int>) {
        SLOTS.forEach { slot ->
            val state = if (slot in slots) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT  // disabled in the manifest
            val component = component(context, slot)
            if (context.packageManager.getComponentEnabledSetting(component) != state) {
                context.packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
    }

    /** Asks the user to add the tile. Android ignores this if they have refused it several times. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun requestAdd(context: Context, slot: Int, name: String) {
        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            component(context, slot),
            name,
            Icon.createWithResource(context, R.drawable.ic_notification),
            context.mainExecutor
        ) { result -> Log.i("Pulse", "Request to add tile $slot: $result") }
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
            Tiles.states.collect { show((it ?: load())[slot]) }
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
            val state = (Tiles.states.value ?: load())[slot]
            when {
                state == null || !state.canRun -> openApp()
                state.isRunning -> {}
                // Scripts can use saved secrets, so don't let anyone run them from the lock screen
                isSecure -> unlockAndRun { run(state.automationId) }
                else -> run(state.automationId)
            }
        }
    }

    /** For when the service that knows the current state isn't running. */
    private suspend fun load() = tileStates(AutomationStore(this).load())

    private fun show(state: TileState?) {
        val tile = qsTile ?: return
        tile.label = state?.name ?: Tiles.label(slot)
        tile.subtitle = state?.subtitle ?: "Not in use"
        tile.state = if (state?.isRunning == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private fun run(automationId: String) {
        val intent = Intent(this, AutomationService::class.java)
            .setAction(AutomationService.ACTION_RUN)
            .putExtra(AutomationService.EXTRA_AUTOMATION_ID, automationId)
        try {
            startForegroundService(intent)
        } catch (e: IllegalStateException) {
            // Android 12+ can refuse to start the service from the background; opening the app starts it
            Log.w("Pulse", "Couldn't run from a tile", e)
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
