package com.gowthamg.automaton.model

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

// Sunrise and sunset from NOAA's General Solar Position Calculations, without a network.
// https://gml.noaa.gov/grad/solcalc/solareqns.PDF
private const val DAY_MS = 86_400_000L

/** Longer than a polar day or night, after which there is an event again. */
private const val MAX_SEARCH_DAYS = 370

/**
 * The sunrise or sunset of the solar day whose noon at [longitude] is on the day [epochDay] days after
 * 1970-01-01, or null if the sun doesn't rise or set then. It can fall on the day before or after in UTC.
 */
private fun sunTimeOn(epochDay: Long, event: SunEvent, latitude: Double, longitude: Double): Long? {
    val midnight = epochDay * DAY_MS
    val noon = 720 - 4 * longitude
    // First with the sun as it is at noon, then as it is at the time that gives
    val estimate = minutesAfterMidnight(midnight, noon, event, latitude, longitude) ?: return null
    val minutes = minutesAfterMidnight(midnight, estimate, event, latitude, longitude) ?: estimate
    return midnight + Math.round(minutes) * 60_000
}

/** When the event is, in minutes after [midnight] UTC, for the sun's position [at] minutes after it. */
private fun minutesAfterMidnight(
    midnight: Long,
    at: Double,
    event: SunEvent,
    latitude: Double,
    longitude: Double
): Double? {
    val date = LocalDate.ofEpochDay(midnight / DAY_MS)
    // The fraction of the year, in radians
    val g = 2 * PI / date.lengthOfYear() * (date.dayOfYear - 1 + (at / 60 - 12) / 24)
    val equationOfTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) -
        0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
    val declination = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) +
        0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
    val lat = latitude * PI / 180
    // 90.833 degrees allows for refraction and the size of the sun
    val cosHourAngle = cos(90.833 * PI / 180) / (cos(lat) * cos(declination)) - tan(lat) * tan(declination)
    if (cosHourAngle !in -1.0..1.0) return null
    val hourAngle = acos(cosHourAngle) * 180 / PI
    val signed = if (event == SunEvent.SUNRISE) hourAngle else -hourAngle
    return 720 - 4 * (longitude + signed) - equationOfTime
}

/** The first time strictly after [nowMs] that [trigger] is due, or null without a location. */
fun nextSunTime(trigger: Trigger.Sun, nowMs: Long): Long? = sunTimes(trigger, nowMs, step = 1).firstOrNull { it > nowMs }

/** The latest time up to [nowMs] that [trigger] was due, or null without a location. */
fun lastSunTime(trigger: Trigger.Sun, nowMs: Long): Long? = sunTimes(trigger, nowMs, step = -1).firstOrNull { it <= nowMs }

/** The trigger's times, with its offset, going forwards or back from a little before or after [nowMs]. */
private fun sunTimes(trigger: Trigger.Sun, nowMs: Long, step: Int): Sequence<Long> {
    val latitude = trigger.latitude ?: return emptySequence()
    val longitude = trigger.longitude ?: return emptySequence()
    val offset = trigger.offset * 60_000L
    val start = floor((nowMs - offset).toDouble() / DAY_MS).toLong() - 2 * step
    return (0..MAX_SEARCH_DAYS).asSequence().mapNotNull { i ->
        sunTimeOn(start + i * step, trigger.event, latitude, longitude)?.plus(offset)
    }
}
