package com.gowthamg.automaton.model

/** A start for a new automation, which the user adjusts. Some have something left to choose, such as an app. */
class Idea(
    val name: String,
    val trigger: Trigger,
    val actions: List<Action>,
    val conditions: Condition.Group = NO_CONDITIONS,
    /** What it does in plain words, for the ideas on the empty home screen. */
    val summary: String? = null
)

val IDEAS = listOf(
    Idea(
        "Silence at night",
        Trigger.DailyTime(22, 0),
        listOf(Action.DoNotDisturb(true)),
        summary = "Turns Do Not Disturb on every night"
    ),
    Idea(
        "A new wallpaper every morning",
        Trigger.DailyTime(7, 0),
        // A random photo each time, without an account. It redirects to fastly.picsum.photos.
        listOf(Action.SetWallpaper("https://picsum.photos/1080/2400", WallpaperScreen.BOTH))
    ),
    Idea("Read messages aloud", Trigger.AppNotification("", ""), listOf(Action.Speak("{title} says: {text}"))),
    Idea(
        "Unplug reminder",
        Trigger.BatteryLevel(80, BatteryCondition.ABOVE),
        listOf(Action.Alarm("Battery at {battery}%", "You can unplug the charger")),
        Condition.Group(conditions = listOf(Condition.Charger(connected = true))),
        summary = "Rings when your charging phone passes 80%"
    ),
    Idea(
        "Start music with headphones",
        Trigger.Headphones(connected = true),
        listOf(Action.SetVolume(VolumeType.MEDIA, 40), Action.OpenApp(""))
    ),
    Idea(
        "Torch for a minute",
        Trigger.Manual,
        listOf(Action.Torch(true), Action.Wait(60), Action.Torch(false)),
        summary = "Turns the torch on, then off again"
    ),
    Idea(
        "Find my phone",
        Trigger.AppNotification("", "find my phone"),
        listOf(Action.Alarm("Find my phone", "{app}: {title}"))
    ),
    Idea(
        "Plug in before bed",
        Trigger.DailyTime(22, 0),
        listOf(Action.Notify("Battery at {battery}%", "Plug in before you sleep")),
        Condition.Group(
            conditions = listOf(
                Condition.Battery(40, BatteryCondition.BELOW),
                Condition.Charger(connected = false)
            )
        )
    ),
    Idea(
        "In the car",
        Trigger.Bluetooth("", "", connected = true),
        listOf(Action.SetVolume(VolumeType.MEDIA, 80), Action.OpenApp(""))
    ),
    Idea("Vibrate at work", Trigger.Wifi("", connected = true), listOf(Action.SetSound(SoundMode.VIBRATE))),
    Idea(
        "Read shared text aloud",
        Trigger.Share,
        listOf(Action.Speak("{text}")),
        summary = "Reads out text you share to Automaton"
    )
)

/**
 * The ideas on the empty home screen. None has anything left to choose, and each has a different trigger.
 */
val STARTER_IDEAS = listOf("Silence at night", "Unplug reminder", "Torch for a minute", "Read shared text aloud")
    .map { name -> IDEAS.first { it.name == name } }

/**
 * A second automation, without a name, that undoes what this one leaves changed on the phone, or null if there
 * is nothing to undo, no telling when, or one of the [others] already does. It has no conditions: if they
 * weren't met when it is time to undo, the phone would stay as it is.
 */
fun Automation.undoing(others: List<Automation>): Automation? {
    // Only the last of each kind counts, since it may have undone an earlier one itself
    val undo = actions.orEmpty().associateBy { it::class }.values.mapNotNull { it.undone() }
    val trigger = triggers.singleOrNull()?.opposite()
    if (undo.isEmpty() || trigger == null) return null
    val exists = others.any { other ->
        other.id != id && other.actions.orEmpty().containsAll(undo) &&
            other.triggers.any { it == trigger || it is Trigger.DailyTime && trigger is Trigger.DailyTime }
    }
    if (exists) return null
    return Automation(name = "", triggers = listOf(trigger), script = undo.toScript(), actions = undo, enabled = enabled)
}

/** Null for what doesn't stay, and for what can't be undone without knowing how it was before. */
private fun Action.undone(): Action? = when (this) {
    is Action.SetSound -> Action.SetSound(SoundMode.NORMAL).takeIf { mode != SoundMode.NORMAL }
    is Action.DoNotDisturb -> Action.DoNotDisturb(false).takeIf { on }
    is Action.Torch -> Action.Torch(false).takeIf { on }
    else -> null
}

/** For a time of day this is only a guess that the user should confirm. */
private fun Trigger.opposite(): Trigger? = when (this) {
    is Trigger.Charger -> copy(connected = !connected)
    is Trigger.UsbDevice -> copy(connected = !connected)
    is Trigger.Vpn -> copy(connected = !connected)
    is Trigger.Headphones -> copy(connected = !connected)
    // Turning off is also the closest there is to locking the phone
    is Trigger.Screen -> copy(state = if (state == ScreenState.OFF) ScreenState.ON else ScreenState.OFF)
    is Trigger.Wifi -> copy(connected = !connected)
    is Trigger.Bluetooth -> copy(connected = !connected)
    // Early or late was for the other end of the event
    is Trigger.CalendarEvent -> copy(atStart = !atStart, offset = 0)
    is Trigger.DailyTime -> copy(hour = (hour + 9) % 24)
    is Trigger.Sun -> copy(event = if (event == SunEvent.SUNSET) SunEvent.SUNRISE else SunEvent.SUNSET)
    else -> null
}
