package com.gowthamg.automaton.model

/** What the user can allow in Android so that automations work as expected. */
enum class Access {
    NOTIFICATIONS, BACKGROUND, EXACT_ALARMS,

    /** Location, all the time and turned on: Android treats the name of a Wi-Fi network as a location. */
    WIFI_NAMES,

    /** "Nearby devices" on Android 12+, which older versions allow without asking. */
    BLUETOOTH,

    /** Reading the calendar, for triggers, conditions and scripts. */
    CALENDAR,

    /** Reading and changing the calendar, for scripts that add events. */
    CALENDAR_EDIT,

    /** Receiving text messages, for their trigger. */
    SMS,

    /** "Notification access": what other apps' notifications say, and what they are playing. */
    READ_NOTIFICATIONS,

    /** Lets scripts silence the phone. */
    DO_NOT_DISTURB,

    /** "Modify system settings": the screen's brightness and timeout. */
    SYSTEM_SETTINGS,

    /** "Display over other apps": lets a script open apps and links while Automaton is in the background. */
    DISPLAY_OVER_APPS
}
