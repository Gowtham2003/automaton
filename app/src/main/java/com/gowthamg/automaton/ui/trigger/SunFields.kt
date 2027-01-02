package com.gowthamg.automaton.ui.trigger

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.gowthamg.automaton.model.SunEvent
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.nextSunTime
import com.gowthamg.automaton.ui.common.ProblemText
import com.gowthamg.automaton.ui.common.SecondaryText
import com.gowthamg.automaton.ui.common.timeOfDay
import kotlin.math.abs
import kotlin.math.sign

private const val DEFAULT_OFFSET = 30

/** [showProblem] once the user tried to save without a location. */
@Composable
internal fun SunFields(trigger: Trigger.Sun, showProblem: Boolean, putBack: Boolean, onChange: (Trigger.Sun) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(SunEvent.SUNRISE to "Sunrise", SunEvent.SUNSET to "Sunset").forEach { (event, label) ->
            FilterChip(trigger.event == event, onClick = { onChange(trigger.copy(event = event)) }, label = { Text(label) })
        }
    }
    OffsetFields(trigger.offset) { onChange(trigger.copy(offset = it)) }
    if (putBack) {
        val end = if (trigger.event == SunEvent.SUNSET) "sunrise" else "sunset"
        Text("Until $end", style = MaterialTheme.typography.labelLarge)
        OffsetFields(trigger.untilOffset ?: 0) { onChange(trigger.copy(untilOffset = it)) }
    }
    LocationFields(trigger, showProblem, onChange)

    if (trigger.hasLocation) {
        val now = System.currentTimeMillis()
        val next = nextSunTime(trigger.rounded(), now)
        SecondaryText(
            when {
                next == null -> "The sun doesn't ${if (trigger.event == SunEvent.SUNRISE) "rise" else "set"} there."
                else -> "Next run ${nextSunText(next, now)}"
            }
        )
    }
}

/** For example "today at 6:02 pm", or with the date after a polar day or night. */
@Composable
private fun nextSunText(next: Long, now: Long): String {
    val context = LocalContext.current
    val day = DateUtils.isToday(next)
    val date = if (day) "today" else "on " + DateUtils.formatDateTime(
        context, next,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY
    )
    return "$date at ${timeOfDay(next)}"
}

@Composable
private fun OffsetFields(offset: Int, onChange: (Int) -> Unit) {
    // Kept apart from the offset, so that the field stays while its number is being replaced
    var direction by rememberSaveable { mutableIntStateOf(offset.sign) }
    var minutes by rememberSaveable {
        mutableStateOf(if (offset == 0) "$DEFAULT_OFFSET" else "${abs(offset)}")
    }
    fun change(newDirection: Int, newMinutes: String) {
        direction = newDirection
        minutes = newMinutes
        val value = (newMinutes.toIntOrNull() ?: 0).coerceAtMost(Trigger.Sun.MAX_OFFSET)
        onChange(newDirection * value)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-1 to "Before", 0 to "Right then", 1 to "After").forEach { (value, label) ->
            FilterChip(direction == value, onClick = { change(value, minutes) }, label = { Text(label) })
        }
    }
    if (direction != 0) {
        OutlinedTextField(
            value = minutes,
            onValueChange = { text -> change(direction, text.filter { it.isDigit() }.take(3)) },
            label = { Text("Minutes ${if (direction < 0) "before" else "after"}") },
            supportingText = if ((minutes.toIntOrNull() ?: 0) > Trigger.Sun.MAX_OFFSET) {
                { Text("At most ${Trigger.Sun.MAX_OFFSET}, so ${Trigger.Sun.MAX_OFFSET} is used.") }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
    }
}

/** A coordinate as typed, or null if it isn't one up to [max] degrees either way. */
private fun coordinate(text: String, max: Int): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { abs(it) <= max }

@Composable
private fun LocationFields(trigger: Trigger.Sun, showProblem: Boolean, onChange: (Trigger.Sun) -> Unit) {
    val context = LocalContext.current
    var latitude by rememberSaveable { mutableStateOf(trigger.latitude?.toString().orEmpty()) }
    var longitude by rememberSaveable { mutableStateOf(trigger.longitude?.toString().orEmpty()) }
    var status by remember { mutableStateOf<String?>(null) }
    var isLocating by remember { mutableStateOf(false) }
    val cancellation = remember { CancellationSignal() }
    DisposableEffect(Unit) { onDispose { cancellation.cancel() } }
    val current by rememberUpdatedState(trigger)

    fun type(newLatitude: String, newLongitude: String) {
        latitude = newLatitude
        longitude = newLongitude
        onChange(current.copy(latitude = coordinate(newLatitude, 90), longitude = coordinate(newLongitude, 180)))
    }

    val askForLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            status = "Location wasn't allowed. Type the latitude and longitude instead."
            return@rememberLauncherForActivityResult
        }
        isLocating = true
        status = null
        context.locateOnce(cancellation) { location ->
            isLocating = false
            if (location == null) {
                status = "Couldn't find the location. Check that location is on, or type it instead."
            } else {
                val found = current.copy(latitude = location.latitude, longitude = location.longitude).rounded()
                type(found.latitude.toString(), found.longitude.toString())
            }
        }
    }

    OutlinedButton(
        onClick = { askForLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
        enabled = !isLocating
    ) { Text(if (isLocating) "Finding your location…" else "Use my location") }
    status?.let { ProblemText(it) }
    if (showProblem && !trigger.hasLocation) ProblemText("Add a location first")
    CoordinateField("Latitude", latitude, 90) { type(it, longitude) }
    CoordinateField("Longitude", longitude, 180) { type(latitude, it) }
    SecondaryText("Saved to about a kilometre and only used to work out the sun's times. Exports leave it out.")
}

@Composable
private fun CoordinateField(label: String, text: String, max: Int, onChange: (String) -> Unit) {
    val isWrong = text.isNotBlank() && coordinate(text, max) == null
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(label) },
        isError = isWrong,
        supportingText = if (isWrong) {
            { Text("A number from -$max to $max") }
        } else null,
        singleLine = true,
        // The number keyboard of some phones has no minus sign
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth()
    )
}

/** One approximate fix, or the last known one, or null. Needs coarse location. */
@SuppressLint("MissingPermission")
private fun Context.locateOnce(cancellation: CancellationSignal, onResult: (Location?) -> Unit) {
    val manager = getSystemService(LocationManager::class.java)
    // Coarse location isn't enough for GPS, and the network provider is missing on some phones
    val provider = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        manager.hasProvider(LocationManager.FUSED_PROVIDER)
    ) LocationManager.FUSED_PROVIDER else LocationManager.NETWORK_PROVIDER
    fun lastKnown(): Location? = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
    try {
        LocationManagerCompat.getCurrentLocation(
            manager, provider, cancellation, ContextCompat.getMainExecutor(this)
        ) { onResult(it ?: lastKnown()) }
    } catch (_: SecurityException) {
        onResult(null)
    } catch (_: IllegalArgumentException) {
        // The phone doesn't have the provider
        onResult(null)
    }
}
