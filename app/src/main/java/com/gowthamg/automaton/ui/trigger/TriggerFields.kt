package com.gowthamg.automaton.ui.trigger

import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.Access
import com.gowthamg.automaton.model.BatteryCondition
import com.gowthamg.automaton.model.INTERVALS
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.nextIntervalOccurrence
import com.gowthamg.automaton.ui.common.Draft
import com.gowthamg.automaton.ui.common.MenuItem
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.StepCard
import com.gowthamg.automaton.ui.common.SwitchRow
import kotlin.math.roundToInt

@Composable
internal fun TriggerEditor(
    draft: Draft<Trigger>,
    /** Wi-Fi triggers that get the network name entered in this one. */
    sharingWifiName: List<Draft<Trigger>>,
    showProblems: Boolean,
    missingAccess: Set<Access>,
    onAllow: (Access) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isChangingType by remember { mutableStateOf(false) }
    val colors = draft.value.colors

    StepCard(
        title = draft.value.typeName,
        sentence = draft.value.sentence(),
        isOpen = draft.isOpen,
        onOpenChange = { draft.isOpen = it },
        menu = listOf(MenuItem("Change trigger") { isChangingType = true }, MenuItem("Remove", onRemove)),
        modifier = modifier,
        isNew = draft.isNew,
        headerColor = colors.container,
        headerContentColor = colors.content,
        tile = { TriggerIcon(draft.value, size = 24.dp) }
    ) {
        when (val trigger = draft.value) {
            is Trigger.Manual ->
                SecondaryText("Tap Run now to start it, or press and hold the Automaton icon, which shows the first four. After saving, you can also add it to Quick Settings or a home screen widget.")
            is Trigger.Share ->
                SecondaryText("In another app, tap Share, then Automaton, then this routine. The script gets the text or link in atm.context.trigger.")
            is Trigger.NetworkChange ->
                SecondaryText("When the phone changes between Wi-Fi, mobile data and no network.")
            is Trigger.Wifi -> WifiFields(trigger, isShared = sharingWifiName.isNotEmpty()) { changed ->
                if (changed.ssid != trigger.ssid) {
                    sharingWifiName.forEach { it.value = (it.value as Trigger.Wifi).copy(ssid = changed.ssid) }
                }
                draft.value = changed
            }
            is Trigger.DailyTime -> DailyTimeField(trigger) { draft.value = it }
            is Trigger.Interval -> IntervalField(trigger) { draft.value = it }
            is Trigger.Sun -> SunFields(trigger, showProblems) { draft.value = it }
            is Trigger.PhoneStart ->
                SecondaryText("After the phone is turned on or restarted, and you unlock it for the first time.")
            is Trigger.BatteryLevel -> BatteryLevelFields(trigger) { draft.value = it }
            is Trigger.Charger -> ChargerField(trigger) { draft.value = it }
            is Trigger.Screen -> ScreenFields(trigger) { draft.value = it }
            is Trigger.UsbDevice -> {
                ConnectedChips(trigger.connected) { draft.value = Trigger.UsbDevice(it) }
                SecondaryText(
                    "Drives, adapters and other accessories plugged into the phone. " +
                        "Android doesn't report plain keyboards and mice, and a charger or computer isn't one."
                )
            }
            is Trigger.Vpn -> {
                ConnectedChips(trigger.connected) { draft.value = Trigger.Vpn(it) }
                SecondaryText(
                    if (Build.VERSION.SDK_INT >= 31) "Any VPN app counts. Android doesn't say which one it is."
                    else "Any VPN app counts, unless it is set to leave Automaton out."
                )
            }
            is Trigger.Headphones -> {
                ConnectedChips(trigger.connected) { draft.value = Trigger.Headphones(it) }
                SecondaryText("Wired, USB or Bluetooth. Bluetooth speakers and cars count too; to choose one device, use Bluetooth device.")
            }
            is Trigger.Bluetooth -> BluetoothFields(
                trigger,
                isAllowed = Access.BLUETOOTH !in missingAccess,
                onAllow = { onAllow(Access.BLUETOOTH) },
                onChange = { draft.value = it }
            )
            is Trigger.Nfc -> NfcFields(trigger, showProblems) { draft.value = it }
            is Trigger.AppNotification -> NotificationFields(trigger, showProblems) { draft.value = it }
            is Trigger.CalendarEvent -> CalendarFields(
                trigger,
                isAllowed = Access.CALENDAR !in missingAccess,
                onAllow = { onAllow(Access.CALENDAR) },
                onChange = { draft.value = it }
            )
        }
    }

    if (isChangingType) {
        TriggerSheet(
            "Change trigger",
            onChoose = { type ->
                isChangingType = false
                if (type.typeName != draft.value.typeName) draft.value = type
                draft.isOpen = true
            },
            onDismiss = { isChangingType = false }
        )
    }
}

@Composable
private fun DailyTimeField(trigger: Trigger.DailyTime, onChange: (Trigger.DailyTime) -> Unit) {
    TimeButton(trigger.hour, trigger.minute) { hour, minute -> onChange(trigger.copy(hour = hour, minute = minute)) }
    SwitchRow("Exactly on time", trigger.exact) { onChange(trigger.copy(exact = it)) }
    SecondaryText(
        if (trigger.exact) "Android treats it like an alarm clock, so it may show an alarm icon and this time as your next alarm."
        else "To save battery, some phones run it a few minutes late."
    )
}

/** Shows a time, and lets the user pick another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeButton(hour: Int, minute: Int, onChange: (hour: Int, minute: Int) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showPicker = true }) {
        Text(timeOfDay(hour, minute), style = MaterialTheme.typography.titleMedium)
    }
    if (showPicker) {
        val state = rememberTimePickerState(hour, minute)
        AlertDialog(
            onDismissRequest = { showPicker = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = { onChange(state.hour, state.minute); showPicker = false }) {
                    Text("OK")
                }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun IntervalField(trigger: Trigger.Interval, onChange: (Trigger.Interval) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        INTERVALS.forEach { minutes ->
            FilterChip(
                selected = trigger.minutes == minutes,
                onClick  = { onChange(Trigger.Interval(minutes)) },
                label    = {
                    Text(
                        when {
                            minutes < 60 -> "$minutes min"
                            minutes == 60 -> "1 hour"
                            else -> "${minutes / 60} hours"
                        }
                    )
                }
            )
        }
    }
    // Shows that it follows the clock rather than starting from now
    val next = nextIntervalOccurrence(trigger.minutes, System.currentTimeMillis())
    Text(
        "Next run at ${timeOfDay(next)}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun WifiFields(trigger: Trigger.Wifi, isShared: Boolean = false, onChange: (Trigger.Wifi) -> Unit) {
    ConnectedChips(trigger.connected) { onChange(trigger.copy(connected = it)) }
    OutlinedTextField(
        value = trigger.ssid,
        onValueChange = { onChange(trigger.copy(ssid = it)) },
        label = { Text("Network name") },
        placeholder = { Text("Any network") },
        supportingText = {
            val help = if (trigger.ssid.isBlank()) "Leave empty for any Wi-Fi network."
            else "Exactly as in Wi-Fi settings. Android needs location access for this, which you can allow after saving."
            val shared = if (!isShared) ""
            else " Also used when it ${if (trigger.connected) "disconnects" else "connects"}."
            Text(help + shared)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ScreenFields(trigger: Trigger.Screen, onChange: (Trigger.Screen) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ScreenState.ON to "Turns on", ScreenState.OFF to "Turns off", ScreenState.UNLOCKED to "Unlocked")
            .forEach { (state, label) ->
                FilterChip(trigger.state == state, onClick = { onChange(Trigger.Screen(state)) }, label = { Text(label) })
            }
    }
    if (trigger.state == ScreenState.UNLOCKED) {
        SecondaryText("Some phones without a screen lock don't report this.")
    }
    SecondaryText("It isn't started again while an earlier run is still going.")
}

private val PlugType.chipLabel
    get() = when (this) {
        PlugType.ANY -> "Any"
        PlugType.AC -> "Wall charger"
        PlugType.USB -> "USB port"
        PlugType.WIRELESS -> "Wireless"
        PlugType.DOCK -> "Dock"
    }

@Composable
private fun ChargerField(trigger: Trigger.Charger, onChange: (Trigger.Charger) -> Unit) {
    ConnectedChips(trigger.connected) { onChange(trigger.copy(connected = it)) }
    SecondaryText("Power from")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Older versions of Android never report a dock, but a plugin may ask for one
        PlugType.entries
            .filter { it != PlugType.DOCK || Build.VERSION.SDK_INT >= 33 || trigger.source == it }
            .forEach { source ->
                FilterChip(
                    selected = trigger.source == source,
                    onClick = { onChange(trigger.copy(source = source)) },
                    label = { Text(source.chipLabel) }
                )
            }
    }
    when (trigger.source) {
        PlugType.USB -> SecondaryText("A computer, or anything else with a USB port that gives power.")
        PlugType.DOCK -> SecondaryText(
            if (Build.VERSION.SDK_INT >= 33) "Only docks that charge the phone and say they are one."
            else "This phone's version of Android can't tell a dock apart, so this never fires."
        )
        else -> {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BluetoothFields(
    trigger: Trigger.Bluetooth,
    isAllowed: Boolean,
    onAllow: () -> Unit,
    onChange: (Trigger.Bluetooth) -> Unit
) {
    ConnectedChips(trigger.connected) { onChange(trigger.copy(connected = it)) }
    if (!isAllowed) {
        SecondaryText("To notice your devices and let you choose one, Automaton needs access to nearby devices.")
        TextButton(onClick = onAllow) { Text("Allow") }
        return
    }
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    // Read again each time, since one may just have been paired
    val devices = remember(expanded) { context.pairedDevices() }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = trigger.name.ifEmpty { ANY_DEVICE },
            onValueChange = {},
            readOnly = true,
            label = { Text("Device") },
            supportingText = if (devices.isEmpty()) {
                { Text("To choose a device, turn Bluetooth on and pair it with your phone first.") }
            } else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (listOf("" to "") + devices).forEach { (address, name) ->
                DropdownMenuItem(
                    text = { Text(name.ifEmpty { ANY_DEVICE }) },
                    onClick = { expanded = false; onChange(trigger.copy(address = address, name = name)) }
                )
            }
        }
    }
}

private const val ANY_DEVICE = "Any device"

/** Addresses and names, by name. Empty while Bluetooth is off. Needs [Access.BLUETOOTH]. */
private fun Context.pairedDevices(): List<Pair<String, String>> = try {
    getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty().map { device ->
        val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) device.alias else null
        device.address to (alias ?: device.name ?: device.address)
    }.sortedBy { it.second.lowercase() }
} catch (_: SecurityException) {
    emptyList()
}

@Composable
internal fun ConnectedChips(connected: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = connected, onClick = { onChange(true) }, label = { Text("Connected") })
        FilterChip(selected = !connected, onClick = { onChange(false) }, label = { Text("Disconnected") })
    }
}

@Composable
internal fun BatteryLevelFields(trigger: Trigger.BatteryLevel, onChange: (Trigger.BatteryLevel) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = trigger.condition == BatteryCondition.BELOW,
                onClick  = { onChange(trigger.copy(condition = BatteryCondition.BELOW)) },
                label    = { Text("Below") }
            )
            FilterChip(
                selected = trigger.condition == BatteryCondition.ABOVE,
                onClick  = { onChange(trigger.copy(condition = BatteryCondition.ABOVE)) },
                label    = { Text("Above") }
            )
            Text("${trigger.threshold}%", style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value = trigger.threshold.toFloat(),
            onValueChange = { onChange(trigger.copy(threshold = it.roundToInt())) },
            valueRange = 1f..99f,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
