package com.gowthamg.automaton.ui.trigger

import kotlin.math.abs
import com.gowthamg.automaton.model.SunEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.ScreenState
import com.gowthamg.automaton.model.TRIGGER_TYPES
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.tagId
import com.gowthamg.automaton.ui.common.AutomatonIcons
import com.gowthamg.automaton.ui.common.STEP_TILE_SIZE
import com.gowthamg.automaton.ui.common.ScriptSheet
import com.gowthamg.automaton.ui.common.SectionTitle
import com.gowthamg.automaton.ui.common.Step
import com.gowthamg.automaton.ui.common.TypeRow
import com.gowthamg.automaton.ui.common.appName
import com.gowthamg.automaton.ui.common.timeOfDay
import com.gowthamg.automaton.ui.theme.LocalTriggerPalette
import com.gowthamg.automaton.ui.theme.TriggerColors

private val Trigger.icon: ImageVector
    get() = when (this) {
        is Trigger.Manual -> AutomatonIcons.Tap
        is Trigger.Share -> Icons.Filled.Share
        is Trigger.NetworkChange -> AutomatonIcons.Wifi
        is Trigger.Wifi -> AutomatonIcons.Router
        is Trigger.DailyTime -> AutomatonIcons.Clock
        is Trigger.Sun -> AutomatonIcons.Sun
        is Trigger.Interval -> AutomatonIcons.Repeat
        is Trigger.PhoneStart -> AutomatonIcons.Power
        is Trigger.BatteryLevel -> AutomatonIcons.Battery
        is Trigger.Charger -> AutomatonIcons.Plug
        is Trigger.Headphones -> AutomatonIcons.Headphones
        is Trigger.Vpn -> AutomatonIcons.Key
        is Trigger.UsbDevice -> AutomatonIcons.Usb
        is Trigger.Screen -> AutomatonIcons.Screen
        is Trigger.Bluetooth -> AutomatonIcons.Bluetooth
        is Trigger.Nfc -> AutomatonIcons.Nfc
        is Trigger.AppNotification -> Icons.Filled.Notifications
        is Trigger.CalendarEvent -> Icons.Filled.DateRange
        is Trigger.TextMessage -> Icons.Filled.Email
    }

internal val Trigger.colors: TriggerColors
    @Composable get() = LocalTriggerPalette.current.let {
        when (this) {
            is Trigger.Manual -> it.manual
            is Trigger.Share -> it.share
            is Trigger.NetworkChange -> it.network
            is Trigger.Wifi -> it.wifi
            is Trigger.DailyTime -> it.time
            is Trigger.Sun -> it.sun
            is Trigger.Interval -> it.repeat
            is Trigger.PhoneStart -> it.start
            is Trigger.BatteryLevel -> it.battery
            is Trigger.Charger -> it.charger
            is Trigger.Headphones -> it.headphones
            is Trigger.Vpn -> it.vpn
            is Trigger.UsbDevice -> it.usb
            is Trigger.Screen -> it.screen
            is Trigger.Bluetooth -> it.bluetooth
            is Trigger.Nfc -> it.nfc
            is Trigger.AppNotification -> it.notification
            is Trigger.CalendarEvent -> it.calendar
            is Trigger.TextMessage -> it.sms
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
internal fun TriggerIcon(trigger: Trigger, size: Dp = 32.dp) {
    Icon(trigger.icon, contentDescription = null, modifier = Modifier.size(size))
}

/** The parts of the sheet to choose a trigger in. */
private enum class TriggerGroup(val title: String) {
    TIME("At a time"),
    YOU("When you do something"),
    CONNECTIONS("When a connection changes"),
    PHONE("When something happens on the phone")
}

private val Trigger.group: TriggerGroup
    get() = when (this) {
        is Trigger.DailyTime, is Trigger.Sun, is Trigger.Interval, is Trigger.CalendarEvent -> TriggerGroup.TIME
        is Trigger.Manual, is Trigger.Share, is Trigger.Nfc -> TriggerGroup.YOU
        is Trigger.NetworkChange, is Trigger.Wifi, is Trigger.Vpn, is Trigger.UsbDevice, is Trigger.Headphones, is Trigger.Bluetooth -> TriggerGroup.CONNECTIONS
        is Trigger.PhoneStart, is Trigger.BatteryLevel, is Trigger.Charger, is Trigger.Screen,
        is Trigger.AppNotification, is Trigger.TextMessage -> TriggerGroup.PHONE
    }

private val Trigger.typeDescription: String
    get() = when (this) {
        is Trigger.Manual -> "Only when you tap Run now, a tile or a widget"
        is Trigger.Share -> "You share text or a link from another app"
        is Trigger.NetworkChange -> "Between Wi-Fi, mobile data and no network"
        is Trigger.Wifi -> "Connects or disconnects, any network or one"
        is Trigger.DailyTime -> "Every day at the time you set"
        is Trigger.Sun -> "Follows the daylight through the year"
        is Trigger.Interval -> "From every 15 minutes to every 12 hours"
        is Trigger.PhoneStart -> "After it was turned on or restarted"
        is Trigger.BatteryLevel -> "Goes below or above a percentage"
        is Trigger.Charger -> "Connects or disconnects, any or one kind"
        is Trigger.Headphones -> "Wired, USB or Bluetooth"
        is Trigger.Vpn -> "Any VPN connects or disconnects"
        is Trigger.UsbDevice -> "Such as a drive or an adapter"
        is Trigger.Screen -> "Turns on or off, or you unlock the phone"
        is Trigger.Bluetooth -> "Such as your car, watch or speaker"
        is Trigger.Nfc -> "You hold the phone to a tag"
        is Trigger.AppNotification -> "From an app, or with words you choose"
        is Trigger.CalendarEvent -> "An event starts or ends"
        is Trigger.TextMessage -> "From a sender, or with words you choose"
    }

@Composable
internal fun TriggerSheet(title: String, onChoose: (Trigger) -> Unit, onDismiss: () -> Unit) {
    ScriptSheet(title, onDismiss) {
        TriggerGroup.entries.forEach { group ->
            Column {
                SectionTitle(group.title)
                TRIGGER_TYPES.filter { it.group == group }.forEach { type ->
                    TypeRow(type.typeName, type.typeDescription, onClick = { onChoose(type) }) {
                        TriggerTile(type, size = 40.dp)
                    }
                }
            }
        }
    }
}

/** Any one of them is enough, so all but the first start with "or". */
@Composable
internal fun List<Trigger>.steps(): List<Step> = withOneDaily().mapIndexed { i, trigger ->
    val sentence = if (trigger.isGroupedDaily) dailySentence(dailyTimes()) else trigger.sentence()
    Step(if (i == 0) sentence else "Or ${sentence.replaceFirstChar { it.lowercase() }}") {
        TriggerTile(trigger, size = STEP_TILE_SIZE)
    }
}

/** A row for each trigger, with all daily times in one. */
@Composable
internal fun TriggerRows(triggers: List<Trigger>) {
    triggers.withOneDaily().forEach { trigger ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TriggerTile(trigger, size = 36.dp)
            Text(if (trigger.isGroupedDaily) dailySentence(triggers.dailyTimes()) else trigger.sentence())
        }
    }
}

/** For example "When the battery is below 20%". With [noteMissing], it says what is still to be set up. */
@Composable
internal fun Trigger.sentence(noteMissing: Boolean = true): String = when (this) {
    is Trigger.Manual -> "When you start it"
    is Trigger.Share -> "When you share text or a link to Automaton"
    is Trigger.NetworkChange -> "When the network changes"
    is Trigger.Wifi -> if (connected) "When connected to $network" else "When disconnected from $network"
    is Trigger.DailyTime ->
        if (until == null) "Every day at ${timeOfDay(hour, minute)}"
        else "Every day from ${timeOfDay(hour, minute)} to ${timeOfDay(until / 60, until % 60)}"
    is Trigger.Interval -> displayName
    is Trigger.Sun -> when {
        untilOffset == null -> if (offset == 0) "At $time" else displayName
        else -> "From ${sunMoment(event, offset)} to " +
            sunMoment(if (event == SunEvent.SUNSET) SunEvent.SUNRISE else SunEvent.SUNSET, untilOffset)
    } + note(noteMissing && !hasLocation, "no location yet")
    is Trigger.PhoneStart -> "When the phone starts"
    is Trigger.BatteryLevel -> "When the battery is ${condition.label} $threshold%"
    is Trigger.Charger -> when (source) {
        PlugType.ANY -> if (connected) "When the charger is connected" else "When the charger is disconnected"
        PlugType.AC -> if (connected) "When a wall charger is connected" else "When a wall charger is disconnected"
        PlugType.USB -> if (connected) "When a USB port starts powering the phone" else "When a USB port stops powering the phone"
        PlugType.WIRELESS -> if (connected) "When put on a wireless charger" else "When taken off a wireless charger"
        PlugType.DOCK -> if (connected) "When put on a charging dock" else "When taken off a charging dock"
    }
    is Trigger.Screen -> when (state) {
        ScreenState.ON -> "When the screen turns on"
        ScreenState.OFF -> "When the screen turns off"
        ScreenState.UNLOCKED -> "When the phone is unlocked"
    }
    is Trigger.UsbDevice -> if (connected) "When a USB device is plugged in" else "When a USB device is unplugged"
    is Trigger.Vpn -> if (connected) "When a VPN connects" else "When the VPN disconnects"
    is Trigger.Headphones -> if (connected) "When headphones are connected" else "When headphones are disconnected"
    is Trigger.Bluetooth -> if (connected) "When connected to $device" else "When disconnected from $device"
    is Trigger.Nfc -> when {
        tagId.isEmpty() -> "When you tap an NFC tag" + note(noteMissing, "not scanned yet")
        name.isEmpty() -> "When you tap your NFC tag"
        else -> "When you tap the NFC tag $name"
    }
    is Trigger.AppNotification -> when {
        !isChosen -> "When an app shows a notification" + note(noteMissing, "not chosen yet")
        words.isEmpty() -> "When ${appName(app)} shows a notification"
        app.isEmpty() -> "When a notification contains “$words”"
        else -> "When a notification from ${appName(app)} contains “$words”"
    }
    is Trigger.TextMessage -> when {
        !isChosen -> "When a text arrives" + note(noteMissing, "not chosen yet")
        any -> "When any text arrives"
        words.isBlank() -> "When a text from $from arrives"
        from.isBlank() -> "When a text contains “$words”"
        else -> "When a text from $from contains “$words”"
    }
    is Trigger.CalendarEvent -> buildString {
        val event = if (atStart) "an event starts" else "an event ends"
        val minutes = if (offset == 1) "1 minute" else "$offset minutes"
        append(if (offset == 0) "When $event" else "$minutes ${if (atStart) "before" else "after"} $event")
        if (words.isNotEmpty()) append(" with “$words” in its title")
        if (calendar.isNotEmpty()) append(" in the $calendar calendar")
    }
}

private fun note(show: Boolean, text: String) = if (show) " ($text)" else ""

/** All the triggers in one sentence, short enough for a list: many daily times are only counted. */
@Composable
internal fun List<Trigger>.sentence(): String {
    val sentences = withOneDaily().map {
        if (it.isGroupedDaily) dailySentence(dailyTimes(), maxListed = 3) else it.sentence()
    }
    return sentences.mapIndexed { i, text -> if (i == 0) text else text.replaceFirstChar { it.lowercase() } }
        .joinToString(", or ")
}

/** Daily times share a phrase, but not those with an end, which each have their own window. */
private val Trigger.isGroupedDaily get() = this is Trigger.DailyTime && until == null

/** For example "sunset", or "30 minutes before sunrise". */
private fun sunMoment(event: SunEvent, offset: Int): String {
    val name = if (event == SunEvent.SUNRISE) "sunrise" else "sunset"
    val minutes = if (abs(offset) == 1) "1 minute" else "${abs(offset)} minutes"
    return when {
        offset == 0 -> name
        offset < 0 -> "$minutes before $name"
        else -> "$minutes after $name"
    }
}

/** Only the first of the grouped daily times, which stands for all of them. */
private fun List<Trigger>.withOneDaily(): List<Trigger> {
    val first = indexOfFirst { it.isGroupedDaily }
    return filterIndexed { i, trigger -> !trigger.isGroupedDaily || i == first }
}

/** In order, each with a space that keeps "8:00 am" on one line. */
@Composable
private fun List<Trigger>.dailyTimes(): List<String> = filterIsInstance<Trigger.DailyTime>().filter { it.until == null }
    .map { it.hour * 60 + it.minute }.distinct().sorted()
    .map { timeOfDay(it / 60, it % 60).replace(' ', '\u00A0') }

/** For example "Every day at 8:00 am and 6:00 pm". More [times] than [maxListed] are counted instead. */
internal fun dailySentence(times: List<String>, maxListed: Int = Int.MAX_VALUE): String = when {
    times.size > maxListed -> "${times.size} times a day, from ${times.first()} to ${times.last()}"
    times.size == 1 -> "Every day at ${times.first()}"
    else -> "Every day at ${times.dropLast(1).joinToString()} and ${times.last()}"
}
