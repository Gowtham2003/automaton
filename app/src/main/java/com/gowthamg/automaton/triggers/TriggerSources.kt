package com.gowthamg.automaton.triggers

import com.gowthamg.automaton.model.Automation

/** Everything that listens for triggers. They fire through [TriggerHost.fire]. Main-thread only. */
internal class TriggerSources(host: TriggerHost, find: suspend (id: String) -> Automation?) {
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

    fun close() = sources.forEach { it.close() }
}
