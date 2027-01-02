package com.gowthamg.automaton.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.AutomationService
import com.gowthamg.automaton.AutomationWidget
import com.gowthamg.automaton.access.hasAutostartSwitch
import com.gowthamg.automaton.ui.theme.ThemeChoice
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenAutostart: () -> Unit,
    onBackup: () -> Unit,
    onDebugLog: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val useWallpaper by ThemeChoice.wallpaperColours(context).collectAsState()
    // ListItem has 16dp of its own, which makes up the screens' 20dp margin
    val row = Modifier.padding(horizontal = 4.dp)
    val colors = ListItemDefaults.colors(containerColor = Color.Transparent)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            if (ThemeChoice.isSupported) {
                ListItem(
                    supportingContent = { Text("Match your phone") },
                    trailingContent = { Switch(checked = useWallpaper, onCheckedChange = null) },
                    colors = colors,
                    modifier = Modifier
                        .toggleable(useWallpaper, role = Role.Switch) {
                            ThemeChoice.setWallpaperColours(context, it)
                            scope.launch { AutomationWidget.updateAll(context.applicationContext) }
                        }
                        .then(row)
                ) { Text("Wallpaper colours") }
            }
            ListItem(
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                colors = colors,
                modifier = Modifier
                    .clickable(onClick = onBackup)
                    .then(row)
            ) { Text("Back up and restore") }
            if (hasAutostartSwitch) {
                ListItem(
                    supportingContent = { Text("Turn on Autostart for Automaton") },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    colors = colors,
                    modifier = Modifier
                        .clickable(onClick = onOpenAutostart)
                        .then(row)
                ) { Text("Start after a restart") }
            }
            // Android needs the notification while the service runs; only the user can turn it off
            ListItem(
                supportingContent = { Text("Turn off “Running in the background” on the next screen") },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                colors = colors,
                modifier = Modifier
                    .clickable {
                        context.startActivity(
                            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .putExtra(Settings.EXTRA_CHANNEL_ID, AutomationService.CHANNEL_ID)
                        )
                    }
                    .then(row)
            ) { Text("Hide the background notification") }
            ListItem(
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                colors = colors,
                modifier = Modifier
                    .clickable(onClick = onDebugLog)
                    .then(row)
            ) { Text("Share debug log") }
        }
    }
}
