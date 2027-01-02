package com.gowthamg.automaton.model

/** A start for a new automation, which the user adjusts. Some have something left to choose, such as an app. */
class Idea(
    val name: String,
    val trigger: Trigger,
    val actions: List<Action>,
    val conditions: Condition.Group = NO_CONDITIONS,
    /** What it does in plain words, for the ideas on the empty home screen. */
    val summary: String? = null,
    /** Whether it comes with "Put it back when it ends". */
    val putBack: Boolean = false
)

val IDEAS = listOf(
    Idea(
        "Silence at night",
        Trigger.DailyTime(22, 0, until = 7 * 60),
        listOf(Action.DoNotDisturb(true)),
        summary = "Turns Do Not Disturb on every night",
        putBack = true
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
    Idea("Vibrate at work", Trigger.Wifi("", connected = true), listOf(Action.SetSound(SoundMode.VIBRATE)), putBack = true),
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
