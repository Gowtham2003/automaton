package com.gowthamg.automaton

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.gowthamg.automaton.ui.theme.DarkColors
import com.gowthamg.automaton.ui.theme.GreenPanel
import com.gowthamg.automaton.ui.theme.keepingErrors
import com.gowthamg.automaton.ui.theme.wallpaperPanel
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeColorsTest {
    private val wallpaper = darkColorScheme(
        primary = Color.Blue, primaryContainer = Color.Cyan, onPrimaryContainer = Color.Yellow,
        tertiary = Color.Magenta, error = Color.Green, errorContainer = Color.Green
    )

    @Test fun panelFollowsTheWallpaper() {
        val panel = wallpaperPanel(wallpaper)
        assertEquals(Color.Cyan, panel.background)
        assertEquals(Color.Yellow, panel.content)
        assertEquals(Color.Magenta, panel.signal)
        assertEquals(GreenPanel.failure, panel.failure)
    }

    @Test fun errorColoursStayOurs() {
        val kept = wallpaper.keepingErrors(DarkColors)
        assertEquals(DarkColors.error, kept.error)
        assertEquals(DarkColors.onError, kept.onError)
        assertEquals(DarkColors.errorContainer, kept.errorContainer)
        assertEquals(DarkColors.onErrorContainer, kept.onErrorContainer)
        assertEquals(Color.Blue, kept.primary)
    }
}
