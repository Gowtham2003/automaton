package com.gowthamg.automaton.model

import com.gowthamg.automaton.store.AutomationJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.TimeZone
import kotlin.math.abs

class SunTest {

    private fun at(text: String) = Instant.parse("${text}:00Z").toEpochMilli()

    private fun sun(event: SunEvent, latitude: Double, longitude: Double, offset: Int = 0) =
        Trigger.Sun(event, offset, latitude, longitude)

    private val london = sun(SunEvent.SUNSET, 51.5, 0.0)

    private fun assertNear(expected: String, actual: Long?) =
        assertTrue("$expected, was ${actual?.let(Instant::ofEpochMilli)}", actual != null && abs(actual - at(expected)) <= 120_000)

    @Test
    fun matchesThePublishedTimesOfTheUsNavalObservatory() {
        // https://aa.usno.navy.mil/data/RS_OneYear, in UTC
        val published = listOf(
            Triple(51.5 to 0.0, "2026-06-21T03:43", "2026-06-21T20:21"),
            Triple(51.5 to 0.0, "2026-12-21T08:03", "2026-12-21T15:53"),
            // Southern hemisphere, where the sun rises on the day before in UTC
            Triple(-33.87 to 151.21, "2026-06-20T21:00", "2026-06-21T06:54"),
            Triple(-33.87 to 151.21, "2026-12-20T18:41", "2026-12-21T09:05"),
            // Kiribati, 14 hours ahead of UTC and east of the date line, and Samoa
            Triple(1.87 to -157.36, "2026-03-20T16:33", "2026-03-21T04:40"),
            Triple(-13.83 to -171.75, "2026-09-10T17:25", "2026-09-11T05:23")
        )
        for ((place, rise, set) in published) {
            val (latitude, longitude) = place
            assertNear(rise, nextSunTime(sun(SunEvent.SUNRISE, latitude, longitude), at(rise) - 6 * 3_600_000))
            assertNear(set, nextSunTime(sun(SunEvent.SUNSET, latitude, longitude), at(set) - 6 * 3_600_000))
        }
    }

    @Test
    fun comesOnceADayForAWholeYear() {
        for (longitude in listOf(-180.0, -157.36, 0.0, 179.99)) {
            val trigger = sun(SunEvent.SUNRISE, 40.0, longitude)
            var time = nextSunTime(trigger, at("2026-01-01T00:00"))!!
            repeat(400) {
                val next = nextSunTime(trigger, time)!!
                assertTrue(abs(next - time - 86_400_000) < 5 * 60_000)
                assertEquals(time, lastSunTime(trigger, next - 1))
                time = next
            }
        }
    }

    @Test
    fun offsetsCanCrossMidnight() {
        // The sun sets in Reykjavik at 00:04 UTC on 21 June
        val before = sun(SunEvent.SUNSET, 64.15, -21.94, offset = -30)
        assertNear("2026-06-20T23:34", nextSunTime(before, at("2026-06-20T20:00")))
        val after = sun(SunEvent.SUNSET, 51.5, 0.0, offset = 300)
        assertNear("2026-06-22T01:21", nextSunTime(after, at("2026-06-21T20:30")))
        assertNear("2026-06-22T01:21", lastSunTime(after, at("2026-06-22T02:00")))
    }

    @Test
    fun aPolarDayOrNightIsSkipped() {
        val svalbardSet = sun(SunEvent.SUNSET, 78.22, 15.65)
        val afterSummer = nextSunTime(svalbardSet, at("2026-06-21T00:00"))!!
        assertTrue(afterSummer in at("2026-08-20T00:00")..at("2026-08-28T00:00"))
        val svalbardRise = sun(SunEvent.SUNRISE, 78.22, 15.65)
        val afterWinter = nextSunTime(svalbardRise, at("2026-12-21T00:00"))!!
        assertTrue(afterWinter in at("2027-02-12T00:00")..at("2027-02-20T00:00"))
        assertTrue(lastSunTime(svalbardRise, at("2026-12-21T00:00"))!! < at("2026-11-01T00:00"))
    }

    @Test
    fun neverWithoutALocation() {
        val trigger = Trigger.Sun(SunEvent.SUNSET, 0, null, 0.0)
        assertNull(nextSunTime(trigger, 0))
        assertNull(lastSunTime(trigger, 0))
        assertNull(nextAlarm(listOf(trigger), 0))
    }

    @Test
    fun goesThroughTheSameAlarmsAsDailyTimes() {
        val zone = TimeZone.getTimeZone("Europe/London")
        val triggers = listOf(london, Trigger.DailyTime(9, 0))
        val sunset = nextAlarm(triggers, at("2026-06-21T12:00"), zone)!!
        assertNear("2026-06-21T20:21", sunset)
        // Delivered late
        assertEquals(london, dueTrigger(triggers, sunset + 4 * 60_000, zone))
        assertEquals(london, overdueTrigger(triggers, sunset, sunset + 4 * 60_000, zone))
        assertNull(overdueTrigger(triggers, sunset, sunset + 16 * 60_000, zone))
        // Delivered early: the time it is set for again is the same
        assertEquals(sunset, nextAlarm(triggers, sunset - 3 * 60_000, zone))
        // Once it has run, the next one is the daily time
        assertNear("2026-06-22T08:00", nextAlarm(triggers, sunset, zone))
    }

    @Test
    fun isKeptByStorageButLeftOutOfExports() {
        val trigger = Trigger.Sun(SunEvent.SUNRISE, -15, 51.507222, -0.1275).rounded()
        assertEquals(51.51, trigger.latitude!!, 0.0)
        assertEquals(-0.13, trigger.longitude!!, 0.0)
        assertEquals("15 minutes before sunrise", trigger.time)
        assertEquals(listOf(trigger), AutomationJson.decodeTriggers(AutomationJson.encodeTriggers(listOf(trigger))))
        val unset = Trigger.Sun(SunEvent.SUNSET, 0, null, null)
        assertEquals(listOf(unset), AutomationJson.decodeTriggers(AutomationJson.encodeTriggers(listOf(unset))))
    }
}
