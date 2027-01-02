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
import com.gowthamg.automaton.access.AccessStep
import com.gowthamg.automaton.access.SettingsPage
import com.gowthamg.automaton.access.hasAutostartSwitch
import com.gowthamg.automaton.access.nextStep
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.store.BootStarts
import com.gowthamg.automaton.ui.app.AutomatonApp
import com.gowthamg.automaton.ui.common.BootStart
import com.gowthamg.automaton.ui.theme.AutomatonTheme
import com.gowthamg.automaton.ui.theme.ThemeChoice
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var service by mutableStateOf<AutomationService.LocalBinder?>(null)
    private var missingAccess by mutableStateOf(emptySet<Access>())
    private var isSetupDone by mutableStateOf(false)
    private var isBootMissed by mutableStateOf(false)
    private val prefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }
    private val bootStarts by lazy { BootStarts(this) }

    // The result is read in onResume, which follows the dialog
    private val requestPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Straight on to location all the time, which Android asks for separately
        if (it[Manifest.permission.ACCESS_FINE_LOCATION] == true) ask(Access.WIFI_NAMES)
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
                    val bootStart = BootStart(isBootMissed, onOpen = ::openAutostart, onDismiss = {
                        bootStarts.dismiss()
                        isBootMissed = false
                    })
                    AutomatonApp(tm, missingAccess, onAllow = ::ask, bootStart, isSetupDone = isSetupDone, onSetupDone = {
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
        isBootMissed = bootStarts.isMissed()
        // May have changed in a permission dialog or in Settings
        val before = missingAccess
        missingAccess = findMissingAccess()
        if (Access.NOTIFICATIONS in before && Access.NOTIFICATIONS !in missingAccess) service?.showNotification()
        if (Access.WIFI_NAMES in before && Access.WIFI_NAMES !in missingAccess) service?.triggerManager?.restartWifi()
        service?.triggerManager?.syncAlarms()
        service?.triggerManager?.retryPutBack()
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
        if (!isGranted(Manifest.permission.RECEIVE_SMS)) add(Access.SMS)
        if (!NotificationListener.isAllowed(this@MainActivity)) add(Access.READ_NOTIFICATIONS)
        if (!getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) {
            add(Access.DO_NOT_DISTURB)
        }
        if (!Settings.System.canWrite(this@MainActivity)) add(Access.SYSTEM_SETTINGS)
        if (!Settings.canDrawOverlays(this@MainActivity)) add(Access.DISPLAY_OVER_APPS)
    }

    private fun isGranted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun ask(access: Access) {
        val step = nextStep(
            access, Build.VERSION.SDK_INT, ::isGranted, ::canAsk,
            getSystemService(LocationManager::class.java).isLocationEnabled
        )
        when (step) {
            is AccessStep.Ask -> {
                prefs.edit { putBoolean(step.askedKey, true) }
                requestPermissions.launch(step.permissions.toTypedArray())
            }
            is AccessStep.Open -> open(step.page)
            null -> {}
        }
    }

    /** Once refused for good, Android no longer shows its dialog for a permission. */
    private fun canAsk(permission: String, askedKey: String) =
        !prefs.getBoolean(askedKey, false) || shouldShowRequestPermissionRationale(permission)

    private fun open(page: SettingsPage) {
        val ownPackage = Uri.parse("package:$packageName")
        when (page) {
            SettingsPage.APP -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ownPackage))
            SettingsPage.APP_NOTIFICATIONS -> startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
            SettingsPage.LOCATION -> startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            SettingsPage.BATTERY -> askForBackground()
            SettingsPage.NOTIFICATION_ACCESS -> askToReadNotifications()
            // A list of apps: Android has no public way to open Automaton's own switch
            SettingsPage.DO_NOT_DISTURB -> startFirst(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            SettingsPage.SYSTEM_SETTINGS -> startFirst(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, ownPackage),
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
            )
            // Android 11+ ignores the package and shows the list of apps
            SettingsPage.DISPLAY_OVER_APPS -> startFirst(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, ownPackage),
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            )
            // Only asked for where Android has it
            SettingsPage.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, ownPackage))
            }
        }
    }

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

    /** Xiaomi's list of apps that may start by themselves, else Automaton's page in Settings. */
    private fun openAutostart() {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        if (!hasAutostartSwitch) return startActivity(details)
        val list = Intent().setClassName(
            "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"
        )
        startFirst(list, details)
    }

    /** Starts the first of these that this phone has. */
    private fun startFirst(vararg intents: Intent) {
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try the next one
            } catch (_: SecurityException) {
                // A maker's own page may not be open to other apps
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
    }
}
