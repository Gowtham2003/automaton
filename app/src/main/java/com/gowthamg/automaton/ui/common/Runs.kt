package com.gowthamg.automaton.ui.common

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/** Milliseconds at the start of the day containing [nowMs], and of the next day. */
internal fun dayBounds(nowMs: Long): LongRange {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val start = calendar.timeInMillis
    calendar.add(Calendar.DAY_OF_YEAR, 1)
    return start..calendar.timeInMillis
}

/** "Today", "Yesterday" or a date. */
@Composable
internal fun dayName(epochMs: Long): String {
    val today = dayBounds(System.currentTimeMillis())
    return when {
        epochMs >= today.first -> "Today"
        epochMs >= dayBounds(today.first - 1).first -> "Yesterday"
        else -> SimpleDateFormat("EEEE d MMMM", LocalConfiguration.current.locales[0]).format(Date(epochMs))
    }
}

/** White status bar icons while a dark panel is behind them. */
@Composable
internal fun LightStatusBarIcons() {
    val view = LocalView.current
    val isDark = isSystemInDarkTheme()
    DisposableEffect(isDark) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = !isDark }
    }
}
