package com.gowthamg.pulse

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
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
import com.gowthamg.pulse.ui.PulseApp
import com.gowthamg.pulse.ui.SetupScreen
import com.gowthamg.pulse.ui.theme.PulseTheme

class MainActivity : ComponentActivity() {

    private var service by mutableStateOf<AutomationService.LocalBinder?>(null)
    private var missingAccess by mutableStateOf(emptySet<Access>())
    private var showSetup by mutableStateOf(false)
    private val prefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }

    // The result is read in onResume, which follows the dialog
    private val askForNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = binder as AutomationService.LocalBinder
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val serviceIntent = Intent(this, AutomationService::class.java)
        startForegroundService(serviceIntent)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)

        missingAccess = findMissingAccess()
        showSetup = !prefs.getBoolean(KEY_SETUP_DONE, false) &&
            (Access.BACKGROUND in missingAccess || Access.NOTIFICATIONS in missingAccess)

        enableEdgeToEdge()
        setContent {
            PulseTheme {
                val tm = service?.triggerManager
                if (showSetup) {
                    SetupScreen(missingAccess, onAllow = ::ask, onDone = {
                        prefs.edit { putBoolean(KEY_SETUP_DONE, true) }
                        showSetup = false
                    })
                } else if (tm == null) {
                    Surface {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Starting…") }
                    }
                } else {
                    PulseApp(tm, missingAccess, onAllow = ::ask)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AutomationService.isAppForeground = true
        // May have changed in a permission dialog or in Settings
        val before = missingAccess
        missingAccess = findMissingAccess()
        if (Access.NOTIFICATIONS in before && Access.NOTIFICATIONS !in missingAccess) service?.showNotification()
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
    }

    private fun ask(access: Access) {
        when (access) {
            Access.NOTIFICATIONS -> askForNotifications()
            Access.BACKGROUND -> askForBackground()
            Access.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
    }

    private fun askForNotifications() {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        // Once refused for good, Android no longer shows the dialog, so only Settings can change it
        val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (!prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false) || shouldShowRequestPermissionRationale(permission))
        if (canAsk) {
            prefs.edit { putBoolean(KEY_ASKED_NOTIFICATIONS, true) }
            askForNotifications.launch(permission)
        } else {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
    }

    // Automations must run whenever their trigger happens, which is an accepted use of the exemption
    @SuppressLint("BatteryLife")
    private fun askForBackground() {
        val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        // Xiaomi adds its own screens for this request, so without a package Android asks which app to use
        val attempts = listOf(
            Intent(request).setPackage("com.android.settings"),
            request,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
        for (intent in attempts) {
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
    }
}
