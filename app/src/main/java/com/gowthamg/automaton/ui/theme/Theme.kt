package com.gowthamg.automaton.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalTriggerPalette = staticCompositionLocalOf { LightTriggers }

@Composable
fun AutomatonTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTriggerPalette provides if (darkTheme) DarkTriggers else LightTriggers) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AutomatonTypography,
            content = content
        )
    }
}
