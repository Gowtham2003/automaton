package com.gowthamg.automaton.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.access.hasAutostartSwitch
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.ui.common.AutomatonIcons
import com.gowthamg.automaton.ui.common.LightStatusBarIcons
import com.gowthamg.automaton.ui.theme.LocalPanelColors

/** Why Android has to be asked, naming the routine if there is only one. */
internal fun setupReason(routines: List<Automation>): String {
    val what = routines.singleOrNull()?.let { "“${it.name}”" } ?: "your routines"
    return "To run $what while the app is closed, Android needs your permission."
}

/** Shown once, when there is first a routine that runs on its own. */
@Composable
fun SetupScreen(
    routines: List<Automation>,
    missing: Set<Access>,
    onAllow: (Access) -> Unit,
    onOpenAutostart: () -> Unit,
    onDone: () -> Unit
) {
    val allAllowed = Access.BACKGROUND !in missing && Access.NOTIFICATIONS !in missing

    LightStatusBarIcons()
    Surface(Modifier.fillMaxSize()) {
        Column {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LocalPanelColors.current.background, RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                        .statusBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Keep Automaton running",
                        style = MaterialTheme.typography.headlineLarge,
                        color = LocalPanelColors.current.content
                    )
                    Text(
                        setupReason(routines),
                        style = MaterialTheme.typography.bodyLarge,
                        color = LocalPanelColors.current.secondary
                    )
                }
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    AccessItem(
                        icon = AutomatonIcons.Battery,
                        title = "Run in the background",
                        reason = "To save battery, Android stops apps you aren't using, and your routines would " +
                            "stop too. Allowing this keeps Automaton running and uses a little more battery.",
                        isAllowed = Access.BACKGROUND !in missing,
                        onAllow = { onAllow(Access.BACKGROUND) }
                    )
                    AccessItem(
                        icon = Icons.Filled.Notifications,
                        title = "Show notifications",
                        reason = "Routines use these to tell you things, such as that the battery is low. Android " +
                            "also shows a quiet one while Automaton is running.",
                        isAllowed = Access.NOTIFICATIONS !in missing,
                        onAllow = { onAllow(Access.NOTIFICATIONS) }
                    )
                    if (hasAutostartSwitch) {
                        AccessItem(
                            icon = Icons.Filled.Refresh,
                            title = "Start after a restart",
                            reason = "This phone may not start Automaton again after a restart, and your routines " +
                                "would wait until you open it. Turn on Autostart for Automaton.",
                            isAllowed = false,
                            button = "Open settings",
                            onAllow = onOpenAutostart
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                if (allAllowed) {
                    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
                } else {
                    TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
                }
            }
        }
    }
}

@Composable
private fun AccessItem(
    icon: ImageVector,
    title: String,
    reason: String,
    isAllowed: Boolean,
    onAllow: () -> Unit,
    button: String = "Allow"
) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier
                .size(48.dp)
                .background(colors.primaryContainer, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.onPrimaryContainer)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(reason, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (isAllowed) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = colors.primary)
                    Text("Allowed", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                }
            } else {
                FilledTonalButton(onClick = onAllow) { Text(button) }
            }
        }
    }
}
