package com.gowthamg.automaton.ui.theme

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether this phone's Automaton takes its colours from the wallpaper. Not part of backups. */
object ThemeChoice {
    /** Android has wallpaper colours from version 12. */
    val isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private const val KEY = "wallpaper_colours"
    private var state: MutableStateFlow<Boolean>? = null

    fun wallpaperColours(context: Context): StateFlow<Boolean> = state(context)

    fun setWallpaperColours(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY, on) }
        state(context).value = on && isSupported
    }

    @Synchronized
    private fun state(context: Context) = state
        ?: MutableStateFlow(isSupported && prefs(context).getBoolean(KEY, false)).also { state = it }

    private fun prefs(context: Context) = context.getSharedPreferences("look", Context.MODE_PRIVATE)
}
