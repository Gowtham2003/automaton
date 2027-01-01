package com.gowthamg.automaton

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.ui.app.AutomatonApp
import com.gowthamg.automaton.ui.theme.AutomatonTheme
import com.gowthamg.automaton.ui.theme.ThemeChoice
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var service by mutableStateOf<AutomationService.LocalBinder?>(null)
    private var missingAccess by mutableStateOf(emptySet<Access>())
    private var isSetupDone by mutableStateOf(false)
    private val prefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }

    // The result is read in onResume, which follows the dialog
    private val askForNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val askForBluetooth = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val askForCalendar = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val askForCalendarEdit = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    private val askForBackgroundLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Android only lets apps ask for location all the time once they have it while in use
    private val askForLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[Manifest.permission.ACCESS_FINE_LOCATION] == true) askForWifiNames()
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = binder as AutomationService.LocalBinder
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val useWallpaper = ThemeChoice.wallpaperColours(this)
        setTheme(launchTheme(useWallpaper.value))
        super.onCreate(savedInstanceState)
        // Android draws the launch screen before the app runs, so it is told ahead of time
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lifecycleScope.launch { useWallpaper.collect { splashScreen.setSplashScreenTheme(launchTheme(it)) } }
        }
        val serviceIntent = Intent(this, AutomationService::class.java)
        startForegroundService(serviceIntent)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)

        missingAccess = findMissingAccess()
        isSetupDone = prefs.getBoolean(KEY_SETUP_DONE, false)

        enableEdgeToEdge()
        setContent {
            AutomatonTheme {
                val tm = service?.triggerManager
                if (tm == null) {
                    Surface {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Starting…") }
                    }
                } else {
                    AutomatonApp(tm, missingAccess, onAllow = ::ask, isSetupDone = isSetupDone, onSetupDone = {
                        prefs.edit { putBoolean(KEY_SETUP_DONE, true) }
                        isSetupDone = true
                    })
                }
            }
        }
    }

    private fun launchTheme(useWallpaper: Boolean) =
        if (useWallpaper) R.style.Theme_Automaton_Wallpaper else R.style.Theme_Automaton

    override fun onResume() {
        super.onResume()
        AutomationService.isAppForeground = true
        // May have changed in a permission dialog or in Settings
        val before = missingAccess
        missingAccess = findMissingAccess()
        if (Access.NOTIFICATIONS in before && Access.NOTIFICATIONS !in missingAccess) service?.showNotification()
        if (Access.WIFI_NAMES in before && Access.WIFI_NAMES !in missingAccess) service?.triggerManager?.restartWifi()
        service?.triggerManager?.syncAlarms()
    }

    private fun findMissingAccess(): Set<Access> = buildSet {
        if (!getSystemService(NotificationManager::class.java).areNotificationsEnabled()) add(Access.NOTIFICATIONS)
        if (!getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
            add(Access.BACKGROUND)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) {
            add(Access.EXACT_ALARMS)
        }
        if (!isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            !isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) ||
            !getSystemService(LocationManager::class.java).isLocationEnabled
        ) {
            add(Access.WIFI_NAMES)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isGranted(Manifest.permission.BLUETOOTH_CONNECT)) {
            add(Access.BLUETOOTH)
        }
        if (!isGranted(Manifest.permission.READ_CALENDAR)) add(Access.CALENDAR)
        if (!isGranted(Manifest.permission.READ_CALENDAR) || !isGranted(Manifest.permission.WRITE_CALENDAR)) {
            add(Access.CALENDAR_EDIT)
        }
        if (!NotificationListener.isAllowed(this@MainActivity)) add(Access.READ_NOTIFICATIONS)
        if (!getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) {
            add(Access.DO_NOT_DISTURB)
        }
        if (!Settings.System.canWrite(this@MainActivity)) add(Access.SYSTEM_SETTINGS)
    }

    private fun isGranted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun ask(access: Access) {
        when (access) {
            Access.NOTIFICATIONS -> askForNotifications()
            Access.BACKGROUND -> askForBackground()
            Access.WIFI_NAMES -> askForWifiNames()
            Access.BLUETOOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val permission = Manifest.permission.BLUETOOTH_CONNECT
                if (canAsk(permission, KEY_ASKED_BLUETOOTH)) askForBluetooth.launch(permission) else openAppSettings()
            }
            Access.CALENDAR -> {
                val permission = Manifest.permission.READ_CALENDAR
                if (canAsk(permission, KEY_ASKED_CALENDAR)) askForCalendar.launch(permission) else openAppSettings()
            }
            Access.CALENDAR_EDIT -> {
                val permission = Manifest.permission.WRITE_CALENDAR
                if (canAsk(permission, KEY_ASKED_CALENDAR_EDIT)) {
                    askForCalendarEdit.launch(arrayOf(Manifest.permission.READ_CALENDAR, permission))
                } else {
                    openAppSettings()
                }
            }
            Access.READ_NOTIFICATIONS -> askToReadNotifications()
            // A list of apps: Android has no public way to open Automaton's own switch
            Access.DO_NOT_DISTURB -> startFirst(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            Access.SYSTEM_SETTINGS -> startFirst(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
            )
            Access.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
    }

    private fun askForNotifications() {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canAsk(permission, KEY_ASKED_NOTIFICATIONS)) {
            askForNotifications.launch(permission)
        } else {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
    }

    /**
     * Whether Android will show its dialog for [permission]; if so, call it only right before asking.
     * Once refused for good, Android no longer shows the dialog, so only Settings can change it.
     */
    private fun canAsk(permission: String, askedKey: String): Boolean {
        val canAsk = !prefs.getBoolean(askedKey, false) || shouldShowRequestPermissionRationale(permission)
        if (canAsk) prefs.edit { putBoolean(askedKey, true) }
        return canAsk
    }

    /** Asks for the next thing that is missing. */
    private fun askForWifiNames() {
        val fine = Manifest.permission.ACCESS_FINE_LOCATION
        val background = Manifest.permission.ACCESS_BACKGROUND_LOCATION
        when {
            !isGranted(fine) && canAsk(fine, KEY_ASKED_LOCATION) ->
                askForLocation.launch(arrayOf(fine, Manifest.permission.ACCESS_COARSE_LOCATION))
            isGranted(fine) && !isGranted(background) && canAsk(background, KEY_ASKED_BACKGROUND_LOCATION) ->
                askForBackgroundLocation.launch(background)
            !isGranted(fine) || !isGranted(background) -> openAppSettings()
            !getSystemService(LocationManager::class.java).isLocationEnabled ->
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
    }

    private fun openAppSettings() =
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    // Automations must run whenever their trigger happens, which is an accepted use of the exemption
    @SuppressLint("BatteryLife")
    private fun askForBackground() {
        val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        // Xiaomi adds its own screens for this request, so without a package Android asks which app to use
        startFirst(
            Intent(request).setPackage("com.android.settings"),
            request,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
    }

    /** Opens Automaton's own switch where Android has one, else the list of apps. */
    private fun askToReadNotifications() {
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return startFirst(list)
        val component = NotificationListener.component(this).flattenToString()
        startFirst(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component),
            list
        )
    }

    /** Starts the first of these that this phone has. */
    private fun startFirst(vararg intents: Intent) {
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try the next one
            }
        }
    }

    override fun onPause() {
        super.onPause()
        AutomationService.isAppForeground = false
    }

    override fun onDestroy() {
        unbindService(serviceConnection)
        super.onDestroy()
    }

    private companion object {
        const val KEY_SETUP_DONE = "done"
        const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        const val KEY_ASKED_BLUETOOTH = "asked_bluetooth"
        const val KEY_ASKED_CALENDAR = "asked_calendar"
        const val KEY_ASKED_CALENDAR_EDIT = "asked_calendar_edit"
        const val KEY_ASKED_LOCATION = "asked_location"
        const val KEY_ASKED_BACKGROUND_LOCATION = "asked_background_location"
    }
}
