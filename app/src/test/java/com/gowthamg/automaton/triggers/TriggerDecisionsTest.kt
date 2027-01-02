package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.model.BatteryCondition
import com.gowthamg.automaton.model.Permission
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.ShownNotification
import com.gowthamg.automaton.model.TRIGGER_TYPES
import com.gowthamg.automaton.model.Trigger
import com.gowthamg.automaton.model.textData
import com.gowthamg.automaton.model.joinParts
import com.gowthamg.automaton.model.TextReceived
import com.gowthamg.automaton.model.dueTrigger
import com.gowthamg.automaton.model.isAlarmClock
import com.gowthamg.automaton.model.isMet
import com.gowthamg.automaton.model.isNextAlarmExact
import com.gowthamg.automaton.model.isRandomTagId
import com.gowthamg.automaton.model.nextAlarm
import com.gowthamg.automaton.model.nextDailyOccurrence
import com.gowthamg.automaton.model.nextIntervalOccurrence
import com.gowthamg.automaton.model.notificationData
import com.gowthamg.automaton.model.overdueTrigger
import com.gowthamg.automaton.model.scriptType
import com.gowthamg.automaton.model.sharedData
import com.gowthamg.automaton.model.tagId
import com.gowthamg.automaton.model.triggerInput
import com.gowthamg.automaton.phone.ssidName
import com.gowthamg.automaton.plugin.AutomatonPackage
import com.gowthamg.automaton.ui.common.appName
import com.gowthamg.automaton.ui.trigger.dailySentence
import com.gowthamg.automaton.ui.trigger.sharingWifiName
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class TriggerDecisionsTest {

    private fun next(hour: Int, minute: Int, now: String, zone: String = "Asia/Kolkata"): String {
        val zoneId = ZoneId.of(zone)
        val nowMs = LocalDateTime.parse(now).atZone(zoneId).toInstant().toEpochMilli()
        val nextMs = nextDailyOccurrence(hour, minute, nowMs, TimeZone.getTimeZone(zone))
        return java.time.Instant.ofEpochMilli(nextMs).atZone(zoneId).toLocalDateTime().toString()
    }

    @Test
    fun `daily time later today`() =
        assertEquals("2026-12-25T18:30", next(18, 30, "2026-12-25T10:00:00"))

    @Test
    fun `daily time already passed moves to tomorrow, across the year end`() =
        assertEquals("2027-01-01T08:00", next(8, 0, "2026-12-31T10:00:00"))

    @Test
    fun `an alarm firing exactly on time schedules tomorrow, not itself`() =
        assertEquals("2026-12-26T08:00", next(8, 0, "2026-12-25T08:00:00"))

    @Test
    fun `daily time keeps its wall clock time across daylight saving changes`() {
        assertEquals("2026-03-08T08:00", next(8, 0, "2026-03-07T09:00:00", "America/New_York"))
        assertEquals("2026-11-01T08:00", next(8, 0, "2026-10-31T09:00:00", "America/New_York"))
    }

    @Test
    fun `several daily triggers share one alarm, and the one that came due is identified`() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(time: String) = java.time.Instant.parse("2026-12-25T${time}Z").toEpochMilli()
        val morning = Trigger.DailyTime(8, 0)
        val evening = Trigger.DailyTime(20, 0)
        val triggers = listOf(evening, Trigger.NetworkChange, morning)

        assertEquals(at("08:00:00"), nextAlarm(triggers, at("07:00:00"), utc))
        assertEquals(morning, dueTrigger(triggers, at("08:00:00"), utc))
        assertEquals(at("20:00:00"), nextAlarm(triggers, at("08:00:00"), utc))
        assertEquals("a late alarm", evening, dueTrigger(triggers, at("20:40:00"), utc))
        assertEquals(null, nextAlarm(listOf(Trigger.NetworkChange), at("08:00:00"), utc))
    }

    @Test
    fun `only the alarm of an exact trigger is exact`() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(time: String) = java.time.Instant.parse("2026-12-25T${time}Z").toEpochMilli()
        val exact = Trigger.DailyTime(8, 0, exact = true)
        val triggers = listOf(exact, Trigger.Interval(60), Trigger.DailyTime(20, 30))
        assertFalse(isNextAlarmExact(triggers, at("06:30:00"), utc))
        assertTrue("also due with a repeat", isNextAlarmExact(triggers, at("07:30:00"), utc))
        assertFalse(isNextAlarmExact(triggers, at("08:00:00"), utc))
        assertFalse(isNextAlarmExact(listOf(Trigger.DailyTime(8, 0)), at("07:30:00"), utc))
        assertFalse(isNextAlarmExact(listOf(Trigger.NetworkChange), at("07:30:00"), utc))
    }

    @Test
    fun `an end is as exact as the time it ends`() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(time: String) = java.time.Instant.parse("2026-12-25T${time}Z").toEpochMilli()
        val exact = Trigger.DailyTime(8, 0, exact = true, until = 9 * 60)
        val loose = Trigger.DailyTime(8, 0, until = 9 * 60)
        val end = at("09:00:00")
        assertTrue(isAlarmClock(listOf(exact), listOf(exact to end), end, at("08:30:00"), utc))
        assertFalse(isAlarmClock(listOf(loose), listOf(loose to end), end, at("08:30:00"), utc))
        // An end that isn't exact doesn't become so because the next day's start is
        val other = Trigger.DailyTime(12, 0, exact = true)
        assertFalse(isAlarmClock(listOf(loose, other), listOf(loose to end), end, at("08:30:00"), utc))
        // A start still counts as before
        assertTrue(isAlarmClock(listOf(exact), emptyList(), at("08:00:00"), at("07:30:00"), utc))
    }

    /** The next [count] runs from [now], in local time with the UTC offset. */
    private fun repeats(minutes: Int, now: String, count: Int, zone: String = "Asia/Kolkata"): List<String> {
        val zoneId = ZoneId.of(zone)
        val start = LocalDateTime.parse(now).atZone(zoneId).toInstant().toEpochMilli()
        return generateSequence(start) { nextIntervalOccurrence(minutes, it, TimeZone.getTimeZone(zone)) }
            .drop(1).take(count)
            .map { java.time.Instant.ofEpochMilli(it).atZone(zoneId).toOffsetDateTime().toString() }.toList()
    }

    @Test
    fun `repeats follow the local clock, so setting the alarm again doesn't move them`() {
        val expected = listOf("2026-12-25T10:30+05:30", "2026-12-25T11:00+05:30")
        assertEquals(expected, repeats(30, "2026-12-25T10:00:00", 2))
        assertEquals(expected, repeats(30, "2026-12-25T10:29:59", 2))
        assertEquals(
            "counted from midnight",
            listOf("2026-12-25T16:00+05:30", "2026-12-26T00:00+05:30", "2026-12-26T08:00+05:30"),
            repeats(480, "2026-12-25T10:00:00", 3)
        )
    }

    @Test
    fun `short repeats keep their pace when the clocks change, long ones their clock time`() {
        assertEquals(
            listOf("2026-03-08T01:30-05:00", "2026-03-08T03:00-04:00", "2026-03-08T03:30-04:00"),
            repeats(30, "2026-03-08T01:00:00", 3, "America/New_York")
        )
        assertEquals(
            listOf("2026-11-01T01:00-04:00", "2026-11-01T01:00-05:00", "2026-11-01T02:00-05:00"),
            repeats(60, "2026-11-01T00:30:00", 3, "America/New_York")
        )
        assertEquals(
            listOf("2026-03-08T06:00-04:00", "2026-03-08T12:00-04:00"),
            repeats(360, "2026-03-08T00:30:00", 2, "America/New_York")
        )
        assertEquals(
            listOf("2026-11-01T06:00-05:00", "2026-11-01T12:00-05:00"),
            repeats(360, "2026-11-01T00:30:00", 2, "America/New_York")
        )
    }

    @Test
    fun `an alarm is matched to the daily or repeat trigger that came due`() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(time: String) = java.time.Instant.parse("2026-12-25T${time}Z").toEpochMilli()
        val hourly = Trigger.Interval(60)
        val morning = Trigger.DailyTime(8, 0)
        val later = Trigger.DailyTime(8, 20)

        assertEquals(at("08:20:00"), nextAlarm(listOf(hourly, later), at("08:00:00"), utc))
        assertEquals(later, dueTrigger(listOf(hourly, later), at("08:20:01"), utc))
        assertEquals(hourly, dueTrigger(listOf(hourly, later), at("09:00:01"), utc))
        assertEquals("both due", morning, dueTrigger(listOf(hourly, morning), at("08:00:01"), utc))
        assertEquals(null, dueTrigger(listOf(Trigger.NetworkChange), at("08:00:00"), utc))
    }

    @Test
    fun `an alarm that is held back is run late, but not much too late`() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(time: String) = java.time.Instant.parse("2026-12-25T${time}Z").toEpochMilli()
        val morning = Trigger.DailyTime(8, 0)
        val triggers = listOf(Trigger.Interval(60), morning, Trigger.DailyTime(20, 0))
        fun overdue(dueAt: String, now: String, of: List<Trigger> = triggers) = overdueTrigger(of, at(dueAt), at(now), utc)

        assertEquals(morning, overdue("08:00:00", now = "08:00:43"))
        assertEquals(morning, overdue("08:00:00", now = "08:15:00"))
        assertEquals("too late", null, overdue("08:00:00", now = "08:15:01"))
        assertEquals("not due yet", null, overdue("08:00:00", now = "07:56:12"))
        assertEquals("no longer has that time", null, overdue("08:00:00", "08:01:00", listOf(Trigger.DailyTime(7, 0))))
        assertEquals(null, overdue("08:00:00", "08:01:00", listOf(Trigger.NetworkChange)))
    }

    @Test
    fun `many daily times are counted instead of listed`() {
        assertEquals("Every day at 8:00", dailySentence(listOf("8:00"), maxListed = 3))
        assertEquals("Every day at 8:00 and 9:00", dailySentence(listOf("8:00", "9:00"), maxListed = 3))
        assertEquals("Every day at 8:00, 9:00 and 10:00", dailySentence(listOf("8:00", "9:00", "10:00"), maxListed = 3))
        val four = listOf("8:00", "9:00", "10:00", "11:00")
        assertEquals("4 times a day, from 8:00 to 11:00", dailySentence(four, maxListed = 3))
        assertEquals("Every day at 8:00, 9:00, 10:00 and 11:00", dailySentence(four))
    }

    @Test
    fun `battery thresholds are exclusive`() {
        val below = Trigger.BatteryLevel(20, BatteryCondition.BELOW)
        assertTrue(below.isMet(19))
        assertFalse(below.isMet(20))
        val above = Trigger.BatteryLevel(80, BatteryCondition.ABOVE)
        assertTrue(above.isMet(81))
        assertFalse(above.isMet(80))
    }

    @Test
    fun `edge fires once per transition and again after resetting`() {
        val edges = EdgeDetector()
        assertEquals(
            listOf(false, true, false, false, true),
            listOf(false, true, true, false, true).map { edges.update("a", it) }
        )
    }

    @Test
    fun `primed edge does not fire until the condition clears`() {
        val edges = EdgeDetector()
        edges.prime("a", true)
        assertFalse(edges.update("a", true))
        assertTrue("other automations are independent", edges.update("b", true))
        edges.update("a", false)
        assertTrue(edges.update("a", true))
    }

    @Test
    fun `a Bluetooth device is connected while it has either link`() {
        val tracker = BluetoothTracker()
        tracker.record("buds", 1, connected = true)
        assertEquals(true, tracker.settle("buds"))
        tracker.record("buds", 2, connected = true)
        assertEquals("the second link", null, tracker.settle("buds"))
        tracker.record("buds", 2, connected = false)
        assertEquals("still has the first", null, tracker.settle("buds"))
        tracker.record("buds", 1, connected = false)
        assertEquals(false, tracker.settle("buds"))
    }

    @Test
    fun `brief Bluetooth changes are ignored, and devices from before Automaton started are noticed leaving`() {
        val tracker = BluetoothTracker()
        tracker.record("car", 1, connected = true)
        tracker.record("car", 1, connected = false)
        assertEquals("came and went", null, tracker.settle("car"))
        tracker.record("watch", 1, connected = false)
        assertEquals("was already connected", false, tracker.settle("watch"))
        tracker.record("watch", 1, connected = true)
        assertEquals(true, tracker.settle("watch"))
        tracker.record("watch", 1, connected = false)
        tracker.record("watch", 1, connected = true)
        assertEquals("dropped out briefly", null, tracker.settle("watch"))
    }

    @Test
    fun `turning Bluetooth off disconnects every device once`() {
        val tracker = BluetoothTracker()
        tracker.record("car", 1, connected = true)
        tracker.record("buds", 1, connected = true)
        listOf("car", "buds").forEach { tracker.settle(it) }
        tracker.record("buds", 1, connected = false)
        assertEquals(listOf("car"), tracker.recordAllGone())
        assertEquals(false, tracker.settle("car"))
        assertEquals(false, tracker.settle("buds"))
        assertEquals(emptyList<String>(), tracker.recordAllGone())
    }

    @Test
    fun `a Bluetooth trigger is for its own device or any`() {
        val car = Trigger.Bluetooth("AA", "Car", connected = true)
        assertTrue(car.isFor("AA", true))
        assertFalse(car.isFor("AA", false))
        assertFalse(car.isFor("BB", true))
        assertTrue(Trigger.Bluetooth("", "", connected = true).isFor("BB", true))
    }

    @Test
    fun `an NFC trigger is only for the tag that was scanned`() {
        val desk = Automation(name = "Desk", triggers = listOf(Trigger.Manual, Trigger.Nfc("04A1", "Desk")), script = "")
        assertEquals(Trigger.Nfc("04A1", "Desk"), desk.nfcTrigger("04A1"))
        assertEquals(null, desk.nfcTrigger("04A2"))
        assertEquals(null, desk.copy(enabled = false).nfcTrigger("04A1"))
        assertEquals("not scanned yet", null, desk.copy(triggers = listOf(Trigger.Nfc("", ""))).nfcTrigger(""))
    }

    @Test
    fun `NFC tag IDs are kept as hex and random ones recognised`() {
        assertEquals("04A1FF00", tagId(byteArrayOf(0x04, 0xA1.toByte(), 0xFF.toByte(), 0)))
        assertTrue(isRandomTagId("08A1FF00"))
        assertFalse(isRandomTagId("04A1FF00"))
        assertFalse("longer IDs are fixed", isRandomTagId("08A1FF00112233"))
    }

    /** The events for each reading after the first; "" is a network whose name can't be read. */
    private fun wifiEvents(first: String?, vararg then: String?): List<List<String>> {
        val tracker = WifiTracker()
        assertEquals("the first reading isn't a change", emptyList<Trigger>(), tracker.update(first))
        return then.map { reading -> tracker.update(reading).map { it.displayName } }
    }

    @Test
    fun `joining and leaving Wi-Fi fires for the network and for any network`() {
        assertEquals(
            listOf(
                listOf("Connected to Wi-Fi", "Connected to Home"),
                emptyList(),
                listOf("Disconnected from Home", "Disconnected from Wi-Fi")
            ),
            wifiEvents(null, "Home", "Home", null)
        )
        assertEquals(
            "switching never leaves Wi-Fi",
            listOf(listOf("Disconnected from Home", "Connected to Office")),
            wifiEvents("Home", "Office")
        )
    }

    @Test
    fun `an unreadable Wi-Fi name isn't a change of network`() {
        assertEquals(
            listOf(emptyList(), emptyList(), listOf("Disconnected from Home", "Disconnected from Wi-Fi")),
            wifiEvents("Home", "", "Home", null)
        )
        assertEquals(
            listOf(listOf("Connected to Wi-Fi"), emptyList(), listOf("Disconnected from Home", "Disconnected from Wi-Fi")),
            wifiEvents(null, "", "Home", null)
        )
        assertEquals(listOf(listOf("Disconnected from Wi-Fi")), wifiEvents("", null))
    }

    @Test
    fun `Wi-Fi names are taken out of Android's quotes`() {
        assertEquals("Home", ssidName("\"Home\""))
        assertEquals("a \"b\"", ssidName("\"a \"b\"\""))
        assertEquals("", ssidName("<unknown ssid>"))
        assertEquals("", ssidName(null))
        assertEquals("not text, so in hex", "c328", ssidName("c328"))
    }

    @Test
    fun `a notification matches its app and words, but never an unfinished trigger`() {
        val shown = ShownNotification("com.chat", "Priya", "Running late, sorry")
        assertTrue(Trigger.AppNotification("com.chat", "").isFor(shown))
        assertTrue(Trigger.AppNotification("", "priya").isFor(shown))
        assertTrue(Trigger.AppNotification("com.chat", " LATE ").isFor(shown))
        assertFalse(Trigger.AppNotification("com.bank", "late").isFor(shown))
        assertFalse(Trigger.AppNotification("com.chat", "early").isFor(shown))
        assertFalse(Trigger.AppNotification("", " ").isFor(shown))
    }

    @Test
    fun `a notification shown again only counts if it says something new`() {
        val tracker = NotificationTracker()
        val first = ShownNotification("com.chat", "Priya", "ok", sentAt = 1)
        assertTrue(tracker.update("a", first))
        assertFalse(tracker.update("a", first.copy()))
        assertTrue("the same words sent again", tracker.update("a", first.copy(sentAt = 2)))
        assertTrue(tracker.update("b", first))
        tracker.remove("b")
        assertTrue(tracker.update("b", first))
    }

    @Test
    fun `a script only sees what a notification says if it is allowed to`() {
        val shown = ShownNotification("com.chat", "Priya", "ok")
        assertEquals("Priya", notificationData(shown, "Chat", null).getString("title"))
        assertEquals("Chat", notificationData(shown, "Chat", null).getString("appName"))
        assertEquals(shown.app, notificationData(shown, "Chat", null).getString("packageName"))
        assertEquals("ok", notificationData(shown, "Chat", Permissions(granted = setOf(Permission.READ_NOTIFICATIONS))).getString("text"))
        assertEquals(0, notificationData(shown, "Chat", Permissions(granted = setOf(Permission.NOTIFY))).length())
    }

    @Test
    fun `every trigger's scriptType matches its package type`() {
        TRIGGER_TYPES.forEach { trigger ->
            assertEquals(AutomatonPackage.triggerJson(trigger).getString("type"), trigger.scriptType)
        }
    }

    @Test
    fun `trigger input leaves out empty values, but not shared text`() {
        val wifi = triggerInput("wifi", "Wi-Fi", 5, null, JSONObject().put("connected", true).put("name", ""))
        assertEquals(setOf("type", "label", "time", "connected"), wifi.keys().asSequence().toSet())
        val share = triggerInput("share", "share", 5, 4, sharedData("", ""))
        assertEquals(setOf("type", "label", "time", "scheduledTime", "text"), share.keys().asSequence().toSet())
        assertEquals(4L, share.getLong("scheduledTime"))
    }

    @Test
    fun `change detector ignores repeats and the initial value`() {
        val changes = ChangeDetector("wifi")
        assertEquals(
            listOf(false, true, false, true),
            listOf("wifi", "cellular", "cellular", "wifi").map { changes.update(it) }
        )
    }

    @Test
    fun theFirstWifiTriggerSharesItsNetworkWithTheOppositeOne() {
        val join = Trigger.Wifi("", connected = true)
        val leave = Trigger.Wifi("", connected = false)
        assertEquals(listOf(2), listOf(join, Trigger.Manual, leave).sharingWifiName(0))
        // A later one changes only itself, and one given another network is left alone
        assertEquals(emptyList<Int>(), listOf(join, leave).sharingWifiName(1))
        assertEquals(emptyList<Int>(), listOf(join, leave.copy(ssid = "Home")).sharingWifiName(0))
        assertEquals(emptyList<Int>(), listOf(join, join).sharingWifiName(0))
    }

    @Test
    fun `a text trigger matches its sender and words`() {
        val bank = TextReceived("VK-HDFCBK", "Rs 500 debited")
        assertTrue(Trigger.TextMessage(from = "hdfc").isFor(bank))
        assertTrue(Trigger.TextMessage(words = " DEBITED ").isFor(bank))
        assertFalse(Trigger.TextMessage(from = "hdfc", words = "credited").isFor(bank))
        assertFalse(Trigger.TextMessage().isFor(bank))
        assertFalse(Trigger.TextMessage(from = " ").isFor(bank))
        assertTrue(Trigger.TextMessage(any = true).isFor(bank))
        assertTrue(Trigger.TextMessage(any = true).isFor(TextReceived("", "")))
    }

    @Test
    fun `a number matches however it is typed`() {
        val sent = TextReceived("+919876543210", "hi")
        listOf("+91 98765 43210", "98765-43210", "098765 43210", "(98765) 43210").forEach {
            assertTrue(it, Trigger.TextMessage(from = it).isFor(sent))
        }
        assertFalse(Trigger.TextMessage(from = "43210").isFor(sent))
        assertFalse(Trigger.TextMessage(from = "9876500000").isFor(sent))
        assertTrue(Trigger.TextMessage(from = "57575").isFor(TextReceived("57575", "hi")))
        assertFalse(Trigger.TextMessage(from = "+-").isFor(sent))
    }

    @Test
    fun `a country code may be on either side`() {
        val typed = Trigger.TextMessage(from = "+91 98765 43210")
        listOf("+919876543210", "9876543210", "09876543210").forEach {
            assertTrue(it, typed.isFor(TextReceived(it, "hi")))
        }
        assertFalse(typed.isFor(TextReceived("57575", "hi")))
        assertFalse(typed.isFor(TextReceived("9876500000", "hi")))
        assertTrue(Trigger.TextMessage(from = "01234").isFor(TextReceived("01234", "hi")))
        assertFalse(Trigger.TextMessage(from = "01234").isFor(TextReceived("901234", "hi")))
    }

    @Test
    fun `parts of a long text are joined`() {
        assertEquals(TextReceived("123", "Hello world"), joinParts(listOf("123" to "Hello ", "123" to "world")))
        assertEquals(TextReceived("", ""), joinParts(listOf(null to null)))
        assertNull(joinParts(emptyList()))
    }

    @Test
    fun `a plugin needs permission to read a text`() {
        val message = TextReceived("123", "code")
        assertEquals("123", textData(message, null).getString("sender"))
        assertEquals("code", textData(message, Permissions(granted = setOf(Permission.SMS))).getString("text"))
        assertEquals(0, textData(message, Permissions(granted = setOf(Permission.NOTIFY))).length())
    }
}
