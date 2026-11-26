package com.gowthamg.automaton

/** A start for a new automation, which the user adjusts. Some have something left to choose, such as an app. */
class Idea(
    val name: String,
    val trigger: Trigger,
    val actions: List<Action>,
    val conditions: Condition.Group = NO_CONDITIONS
)

val IDEAS = listOf(
    Idea("Silence at night", Trigger.DailyTime(22, 0), listOf(Action.DoNotDisturb(true))),
    Idea("Read messages aloud", Trigger.AppNotification("", ""), listOf(Action.Speak("{title} says: {text}"))),
    Idea(
        "Charged enough",
        Trigger.BatteryLevel(80, BatteryCondition.ABOVE),
        listOf(Action.Alarm("Battery at {battery}%", "You can unplug the charger")),
        Condition.Group(conditions = listOf(Condition.Charger(connected = true)))
    ),
    Idea(
        "Music with headphones",
        Trigger.Headphones(connected = true),
        listOf(Action.SetVolume(VolumeType.MEDIA, 40), Action.OpenApp(""))
    ),
    Idea(
        "Torch for a minute",
        Trigger.Manual,
        listOf(Action.Torch(true), Action.Wait(60), Action.Torch(false))
    )
)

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
    is Trigger.Headphones -> copy(connected = !connected)
    is Trigger.Wifi -> copy(connected = !connected)
    is Trigger.Bluetooth -> copy(connected = !connected)
    is Trigger.DailyTime -> copy(hour = (hour + 9) % 24)
    else -> null
}
