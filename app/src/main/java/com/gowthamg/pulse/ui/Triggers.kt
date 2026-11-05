package com.gowthamg.pulse.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gowthamg.pulse.Trigger
import com.gowthamg.pulse.ui.theme.LocalTriggerPalette
import com.gowthamg.pulse.ui.theme.TriggerColors
import java.util.Calendar

private val Trigger.icon: ImageVector
    get() = when (this) {
        is Trigger.Manual -> PulseIcons.Tap
        is Trigger.Share -> Icons.Filled.Share
        is Trigger.NetworkChange -> PulseIcons.Wifi
        is Trigger.Wifi -> PulseIcons.Router
        is Trigger.DailyTime -> PulseIcons.Clock
        is Trigger.Interval -> PulseIcons.Repeat
        is Trigger.BatteryLevel -> PulseIcons.Battery
        is Trigger.Charger -> PulseIcons.Plug
        is Trigger.Headphones -> PulseIcons.Headphones
        is Trigger.Bluetooth -> PulseIcons.Bluetooth
        is Trigger.Nfc -> PulseIcons.Nfc
    }

internal val Trigger.colors: TriggerColors
    @Composable get() = LocalTriggerPalette.current.let {
        when (this) {
            is Trigger.Manual -> it.manual
            is Trigger.Share -> it.share
            is Trigger.NetworkChange -> it.network
            is Trigger.Wifi -> it.wifi
            is Trigger.DailyTime -> it.time
            is Trigger.Interval -> it.repeat
            is Trigger.BatteryLevel -> it.battery
            is Trigger.Charger -> it.charger
            is Trigger.Headphones -> it.headphones
            is Trigger.Bluetooth -> it.bluetooth
            is Trigger.Nfc -> it.nfc
        }
    }

/** The trigger's icon in its colour, or in grey if the automation is off. */
@Composable
internal fun TriggerTile(trigger: Trigger, modifier: Modifier = Modifier, size: Dp = 48.dp, active: Boolean = true) {
    val colors = trigger.colors
    Box(
        modifier = modifier
            .size(size)
            .background(
                if (active) colors.container else MaterialTheme.colorScheme.surfaceContainerHighest,
                RoundedCornerShape(size / 3)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            trigger.icon,
            contentDescription = null,
            tint = if (active) colors.content else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size / 2)
        )
    }
}

@Composable
internal fun TriggerIcon(trigger: Trigger) {
    Icon(trigger.icon, contentDescription = null, modifier = Modifier.size(36.dp))
}

@Composable
internal fun TriggerRow(trigger: Trigger) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TriggerTile(trigger, size = 36.dp)
        Text(trigger.sentence())
    }
}

/** For example "When the battery is below 20%". */
@Composable
internal fun Trigger.sentence(): String = when (this) {
    is Trigger.Manual -> "When you start it"
    is Trigger.Share -> "When you share text or a link to Pulse"
    is Trigger.NetworkChange -> "When the network changes"
    is Trigger.Wifi -> if (connected) "When connected to $network" else "When disconnected from $network"
    is Trigger.DailyTime -> "Every day at ${timeOfDay(hour, minute)}"
    is Trigger.Interval -> displayName
    is Trigger.BatteryLevel -> "When the battery is ${condition.label} $threshold%"
    is Trigger.Charger -> if (connected) "When the charger is connected" else "When the charger is disconnected"
    is Trigger.Headphones -> if (connected) "When headphones are connected" else "When headphones are disconnected"
    is Trigger.Bluetooth -> if (connected) "When connected to $device" else "When disconnected from $device"
    is Trigger.Nfc -> when {
        tagId.isEmpty() -> "When you tap an NFC tag (not scanned yet)"
        name.isEmpty() -> "When you tap your NFC tag"
        else -> "When you tap the NFC tag $name"
    }
}

@Composable
internal fun List<Trigger>.sentence(): String {
    val sentences = map { it.sentence() }
    return sentences.mapIndexed { i, text -> if (i == 0) text else text.replaceFirstChar { it.lowercase() } }
        .joinToString(", or ")
}

/** Follows the phone's 12 or 24 hour setting, like the time picker. */
@Composable
internal fun timeOfDay(hour: Int, minute: Int): String = timeOfDay(
    Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }.timeInMillis
)

@Composable
internal fun timeOfDay(epochMs: Long): String =
    DateFormat.getTimeFormat(LocalContext.current).format(epochMs)
