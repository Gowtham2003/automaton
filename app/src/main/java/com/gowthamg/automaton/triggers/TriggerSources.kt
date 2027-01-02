package com.gowthamg.automaton.triggers

import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import com.gowthamg.automaton.model.Automation
import com.gowthamg.automaton.phone.batteryStatus
import com.gowthamg.automaton.phone.currentBatteryLevel
import com.gowthamg.automaton.phone.hasHeadphonesNow
import com.gowthamg.automaton.phone.plugType
import com.gowthamg.automaton.phone.readOccurrences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything that listens for triggers. They fire through [TriggerHost.fire]. Main-thread only. */
internal class TriggerSources(private val host: TriggerHost, find: suspend (id: String) -> Automation?) {
    private val wifi = WifiSource(host)
    private val alarms = AlarmSource(host, find)
    private val power = PowerSource(host)
    private val notifications = NotificationSource(host)
    private val calendar = CalendarSource(host)

    /** Synced in this order. */
    private val sources = listOf(
        NetworkSource(host),
        VpnSource(host),
        UsbSource(host),
        wifi,
        alarms,
        calendar,
        power,
        ScreenSource(host),
        HeadphonesSource(host),
        BluetoothSource(host),
        SmsSource(host),
        notifications
    )

    fun sync() = sources.forEach { it.sync() }

    /** Only the notification listener, which has to be told even if there are no automations. */
    fun syncNotifications() = notifications.sync()

    /** The calendar's alarm is one of them. */
    fun syncAlarms() {
        alarms.sync()
        calendar.sync()
    }

    fun syncCalendar() = calendar.sync()

    /** Call when a run of [automation] has started something that has to be ended by the clock or calendar. */
    fun watchEnds(automation: Automation) {
        alarms.sync(automation)
        calendar.sync()
    }

    fun fireAlarm(id: String) = alarms.fire(id)

    fun cancelAlarm(automation: Automation) {
        alarms.cancel(automation)
        calendar.forget(automation)
    }

    /** Call when an automation is loaded, added or edited, so that an already met condition doesn't fire. */
    fun prime(automation: Automation) = power.prime(automation)

    /** Call with the old version of an automation that is edited or deleted. */
    fun unprime(automation: Automation) = power.unprime(automation)

    fun restartWifi() = wifi.restart()

    /** The Wi-Fi network last read, for conditions. */
    val latestWifi get() = wifi.latest

    /** Waits until the Wi-Fi reading has settled. */
    suspend fun awaitWifi() = wifi.awaitSettled()

    /** The phone as it is now, to find Ends that were missed. */
    suspend fun readings(rebooted: Boolean): Readings {
        wifi.awaitSettled()
        val context = host.context
        val now = System.currentTimeMillis()
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION") // The replacement only tells a network callback
        val vpn = connectivity.allNetworks.any {
            connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
        return Readings(
            plug = context.batteryStatus()?.plugType(),
            battery = context.currentBatteryLevel(),
            screenOn = context.getSystemService(PowerManager::class.java).isInteractive,
            headphones = context.hasHeadphonesNow(),
            vpn = vpn,
            usb = context.getSystemService(UsbManager::class.java)?.deviceList?.isNotEmpty() == true,
            wifi = wifi.latest,
            rebooted = rebooted,
            events = withContext(Dispatchers.IO) { context.readOccurrences(now - DAY_MS, now + DAY_MS) },
            now = now
        )
    }

    fun close() = sources.forEach { it.close() }
}

private const val DAY_MS = 24 * 60 * 60_000L
