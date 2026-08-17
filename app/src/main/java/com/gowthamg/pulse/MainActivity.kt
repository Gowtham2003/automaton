package com.gowthamg.pulse

import android.Manifest
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gowthamg.pulse.ui.theme.PulseTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var triggerManager by mutableStateOf<TriggerManager?>(null)
    private var canScheduleExactAlarms by mutableStateOf(true)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            triggerManager = (binder as AutomationService.LocalBinder).triggerManager
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            triggerManager = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val serviceIntent = Intent(this, AutomationService::class.java)
        startForegroundService(serviceIntent)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }

        // Ask the OS to exempt this app from battery optimizations so the foreground
        // service survives on aggressive OEMs (MIUI, One UI, etc.).
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
            )
        }

        enableEdgeToEdge()
        setContent {
            PulseTheme {
                val tm = triggerManager
                if (tm == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Starting…")
                    }
                    return@PulseTheme
                }

                var selectedTab by rememberSaveable { mutableStateOf(0) }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Filled.Edit, contentDescription = "Editor") },
                                label = { Text("Editor") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Filled.Build, contentDescription = "Automations") },
                                label = { Text("Automations") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Logs") },
                                label = { Text("Logs") }
                            )
                        }
                    }
                ) { innerPadding ->
                    when (selectedTab) {
                        0 -> EditorTab(tm, innerPadding)
                        1 -> AutomationsTab(
                            triggerManager = tm,
                            innerPadding = innerPadding,
                            canScheduleExactAlarms = canScheduleExactAlarms,
                            onAllowExactAlarms = ::requestExactAlarms
                        )
                        2 -> LogsTab(tm, innerPadding)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AutomationService.isAppForeground = true
        // May have changed while the user was in Settings
        canScheduleExactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        triggerManager?.syncAlarms()
    }

    private fun requestExactAlarms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
            )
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
}

@Composable
fun EditorTab(triggerManager: TriggerManager, innerPadding: PaddingValues) {
    var code by rememberSaveable { mutableStateOf(TriggerManager.DEFAULT_EDITOR_CODE) }
    var outputLines by remember { mutableStateOf(emptyList<JsBridge.OutputLine>()) }
    var isRunning by remember { mutableStateOf(false) }
    val errorColor = MaterialTheme.colorScheme.error

    val infiniteTransition = rememberInfiniteTransition(label = "blink")
    val blinkAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "blink"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("JavaScript") },
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            minLines = 6
        )
        Spacer(Modifier.height(12.dp))
        val coroutineScope = rememberCoroutineScope()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    coroutineScope.launch {
                        isRunning = true
                        outputLines = triggerManager.runScript(code)
                        isRunning = false
                    }
                },
                enabled = !isRunning,
                modifier = Modifier.weight(1f)
            ) { Text("Run") }
            if (isRunning) {
                Text(
                    text = "  ● Running",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.alpha(blinkAlpha)
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        if (outputLines.isNotEmpty()) {
            Text("Output:", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildAnnotatedString {
                    outputLines.forEachIndexed { i, line ->
                        if (line.isError) {
                            withStyle(SpanStyle(color = errorColor)) { append(line.text) }
                        } else {
                            append(line.text)
                        }
                        if (i < outputLines.size - 1) append('\n')
                    }
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            )
        }
    }
}

@Composable
fun AutomationsTab(
    triggerManager: TriggerManager,
    innerPadding: PaddingValues,
    canScheduleExactAlarms: Boolean,
    onAllowExactAlarms: () -> Unit
) {
    var editTarget by remember { mutableStateOf<Automation?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    val showExactAlarmHint = !canScheduleExactAlarms &&
        triggerManager.automations.any { it.enabled && it.trigger is Trigger.DailyTime }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
    ) {
        if (triggerManager.automations.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No automations yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap + to create one",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showExactAlarmHint) {
                    item(key = "exact-alarm-hint") { ExactAlarmHint(onAllowExactAlarms) }
                }
                items(triggerManager.automations, key = { it.id }) { automation ->
                    AutomationCard(
                        automation = automation,
                        lastRun = triggerManager.runLogs.firstOrNull { it.automationId == automation.id },
                        onToggle = { triggerManager.update(automation.copy(enabled = !automation.enabled)) },
                        onEdit = { editTarget = automation }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) { Text("+", style = MaterialTheme.typography.headlineSmall) }
    }

    if (showCreate) {
        EditAutomationDialog(
            automation = null,
            onSave = { triggerManager.add(it); showCreate = false },
            onDelete = null,
            onDismiss = { showCreate = false }
        )
    }

    editTarget?.let { target ->
        EditAutomationDialog(
            automation = target,
            onSave = { triggerManager.update(it); editTarget = null },
            onDelete = { triggerManager.remove(target.id); editTarget = null },
            onDismiss = { editTarget = null }
        )
    }
}

@Composable
fun ExactAlarmHint(onAllow: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Daily automations may run late until you allow exact alarms.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAllow) { Text("Allow") }
        }
    }
}

@Composable
fun AutomationCard(
    automation: Automation,
    lastRun: RunRecord?,
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEdit() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    automation.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    automation.trigger.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (lastRun != null) {
                    Spacer(Modifier.height(2.dp))
                    val statusColor = if (lastRun.success)
                        MaterialTheme.colorScheme.tertiary
                    else
                        MaterialTheme.colorScheme.error
                    Text(
                        text = "${timeAgo(lastRun.triggeredAt)}  ·  ${if (lastRun.success) "✓" else "✗"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = automation.enabled, onCheckedChange = { onToggle() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAutomationDialog(
    automation: Automation?,
    onSave: (Automation) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(automation?.name ?: "") }
    var script by rememberSaveable { mutableStateOf(automation?.script ?: DEFAULT_AUTOMATION_SCRIPT) }
    var triggerMenuExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Trigger type selection — track by typeName string so dropdown is decoupled from params
    var selectedTypeName by rememberSaveable {
        mutableStateOf(automation?.trigger?.typeName ?: Trigger.NetworkChange.typeName)
    }

    // DailyTime params
    var timeHour by rememberSaveable {
        mutableStateOf((automation?.trigger as? Trigger.DailyTime)?.hour?.toString() ?: "8")
    }
    var timeMinute by rememberSaveable {
        mutableStateOf((automation?.trigger as? Trigger.DailyTime)?.minute?.toString() ?: "0")
    }

    // BatteryLevel params
    var batteryThreshold by remember {
        mutableFloatStateOf(
            ((automation?.trigger as? Trigger.BatteryLevel)?.threshold ?: 20).toFloat()
        )
    }
    var batteryCondition by remember {
        mutableStateOf(
            (automation?.trigger as? Trigger.BatteryLevel)?.condition ?: BatteryCondition.BELOW
        )
    }

    fun buildTrigger(): Trigger = when (selectedTypeName) {
        Trigger.DailyTime::class.java.simpleName, "Daily at Time" ->
            Trigger.DailyTime(
                hour   = timeHour.toIntOrNull()?.coerceIn(0, 23) ?: 8,
                minute = timeMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0
            )
        Trigger.BatteryLevel::class.java.simpleName, "Battery Level" ->
            Trigger.BatteryLevel(batteryThreshold.toInt(), batteryCondition)
        else -> Trigger.NetworkChange
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete automation?") },
            text = { Text("\"${automation?.name}\" will be permanently removed.") },
            confirmButton = {
                TextButton(onClick = { onDelete?.invoke() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (automation == null) "New Automation" else "Edit Automation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // — Trigger type picker —
                ExposedDropdownMenuBox(
                    expanded = triggerMenuExpanded,
                    onExpandedChange = { triggerMenuExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedTypeName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Trigger") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(triggerMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = triggerMenuExpanded,
                        onDismissRequest = { triggerMenuExpanded = false }
                    ) {
                        TRIGGER_TYPES.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.typeName) },
                                onClick = { selectedTypeName = t.typeName; triggerMenuExpanded = false }
                            )
                        }
                    }
                }

                // — Trigger-specific config —
                when (selectedTypeName) {
                    "Daily at Time" -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = timeHour,
                                onValueChange = { if (it.length <= 2) timeHour = it },
                                label = { Text("Hour (0–23)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = timeMinute,
                                onValueChange = { if (it.length <= 2) timeMinute = it },
                                label = { Text("Minute (0–59)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    "Battery Level" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Threshold: ${batteryThreshold.toInt()}%",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = batteryThreshold,
                                onValueChange = { batteryThreshold = it },
                                valueRange = 1f..99f,
                                steps = 97,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = batteryCondition == BatteryCondition.BELOW,
                                    onClick  = { batteryCondition = BatteryCondition.BELOW },
                                    label    = { Text("Below") }
                                )
                                FilterChip(
                                    selected = batteryCondition == BatteryCondition.ABOVE,
                                    onClick  = { batteryCondition = BatteryCondition.ABOVE },
                                    label    = { Text("Above") }
                                )
                            }
                        }
                    }
                }

                // — Script editor —
                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it },
                    label = { Text("Script") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    minLines = 5
                )

                if (onDelete != null) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) return@Button
                    val trigger = buildTrigger()
                    onSave(
                        (automation ?: Automation(name = name, trigger = trigger, script = script))
                            .copy(name = name.trim(), trigger = trigger, script = script)
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun LogsTab(triggerManager: TriggerManager, innerPadding: PaddingValues) {
    var expandedId by remember { mutableStateOf<String?>(null) }

    if (triggerManager.runLogs.isEmpty()) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No runs yet", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Automations will appear here after they fire",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.padding(innerPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(triggerManager.runLogs, key = { it.id }) { record ->
            val expanded = expandedId == record.id
            val statusColor = if (record.success)
                MaterialTheme.colorScheme.tertiary
            else
                MaterialTheme.colorScheme.error

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedId = if (expanded) null else record.id }
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                record.automationName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                timeAgo(record.triggeredAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (record.success) "✓" else "✗",
                            style = MaterialTheme.typography.titleSmall,
                            color = statusColor
                        )
                    }
                    if (!expanded && record.output.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = record.output.take(80).let { if (record.output.length > 80) "$it…" else it },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (expanded) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = record.output.ifBlank { "(no output)" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (record.success)
                                MaterialTheme.colorScheme.onSurface
                            else
                                MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

fun timeAgo(epochMs: Long): String {
    val diff = System.currentTimeMillis() - epochMs
    return when {
        diff < 60_000L      -> "just now"
        diff < 3_600_000L   -> "${diff / 60_000} min ago"
        diff < 86_400_000L  -> "${diff / 3_600_000} hr ago"
        else                -> "${diff / 86_400_000} days ago"
    }
}

private const val DEFAULT_AUTOMATION_SCRIPT =
    "// context.event  — trigger name\n// context.data   — trigger payload\ntoast('Network: ' + context.data.type);"
