package com.gowthamg.automaton.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource

internal val LocalTriggerPalette = staticCompositionLocalOf { LightTriggers }
internal val LocalPanelColors = staticCompositionLocalOf { GreenPanel }

@Composable
fun AutomatonTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val useWallpaper by ThemeChoice.wallpaperColours(context).collectAsState()
    val ours = if (darkTheme) DarkColors else LightColors
    var colors = ours
    var panel = GreenPanel
    var triggers = if (darkTheme) DarkTriggers else LightTriggers
    // The version is checked again for lint
    if (useWallpaper && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val wallpaper = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        colors = wallpaper.keepingErrors(ours)
        triggers = remember(triggers, wallpaper.primary) { triggers.harmonizedWith(wallpaper.primary) }
        panel = wallpaperPanel(
            tone30 = colorResource(android.R.color.system_accent1_700),
            tone100 = colorResource(android.R.color.system_accent1_100),
            tone200 = colorResource(android.R.color.system_accent1_200),
            third200 = colorResource(android.R.color.system_accent3_200)
        )
    }
    CompositionLocalProvider(
        LocalTriggerPalette provides triggers,
        LocalPanelColors provides panel
    ) {
        MaterialTheme(colorScheme = colors, typography = AutomatonTypography, content = content)
    }
}
