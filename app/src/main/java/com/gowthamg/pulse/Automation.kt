package com.gowthamg.pulse

import java.util.UUID

sealed class Trigger {
    abstract val displayName: String
    abstract val typeName: String

    object NetworkChange : Trigger() {
        override val displayName = "Network Change"
        override val typeName    = "Network Change"
    }

    data class DailyTime(val hour: Int, val minute: Int) : Trigger() {
        override val displayName = "%02d:%02d daily".format(hour, minute)
        override val typeName    = "Daily at Time"
    }

    data class BatteryLevel(val threshold: Int, val condition: BatteryCondition) : Trigger() {
        override val displayName = "Battery ${condition.label} $threshold%"
        override val typeName    = "Battery Level"
    }
}

enum class BatteryCondition(val label: String) {
    BELOW("below"),
    ABOVE("above")
}

/** Display-ordered list of one representative per trigger type, used by the type picker. */
val TRIGGER_TYPES: List<Trigger> = listOf(
    Trigger.NetworkChange,
    Trigger.DailyTime(8, 0),
    Trigger.BatteryLevel(20, BatteryCondition.BELOW)
)

data class Automation(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    /** The script runs when any of these fires. */
    val triggers: List<Trigger>,
    val script: String,
    val enabled: Boolean = true,
    /** Null for automations written in the app, which aren't restricted. Keep it when the script is edited. */
    val permissions: Permissions? = null,
    val settings: List<Setting> = emptyList(),
    /** What the user entered, by setting key. Secrets are encrypted with [SecretBox]. */
    val settingValues: Map<String, Any> = emptyMap(),
    /** Null for automations written in the app and for edited copies of a plugin. */
    val plugin: PluginInfo? = null
) {
    init {
        require(plugin == null || permissions != null) { "A plugin must have permissions" }
    }
}
