package com.gowthamg.automaton.model

/** Where an installed automation came from. [id] identifies updates but proves nothing about the author. */
data class PluginInfo(
    val id: String,
    val version: Int,
    val description: String = "",
    val author: String = "",
    val license: String = "",
    val homepage: String = "",
    /** What it does in a few words, for Explore. */
    val summary: String = "",
    /** Set only for packages bundled with the app, never from the manifest. */
    val official: Boolean = false
)
