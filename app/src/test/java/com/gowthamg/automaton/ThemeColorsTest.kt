package com.gowthamg.automaton

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.gowthamg.automaton.ui.theme.DarkColors
import com.gowthamg.automaton.ui.theme.GreenPanel
import com.gowthamg.automaton.ui.theme.keepingErrors
import com.gowthamg.automaton.ui.theme.wallpaperPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorsTest {
    private val wallpaper = darkColorScheme(
        primary = Color.Blue, primaryContainer = Color.Cyan, onPrimaryContainer = Color.Yellow,
        tertiary = Color.Magenta, error = Color.Green, errorContainer = Color.Green
    )

    // Fixed tones of the wallpaper's palette: 30 and 100 of the accent
    private val panel = wallpaperPanel(
        tone30 = Color(0xFF723523), tone100 = Color(0xFFFFDBD1)
    )

    @Test fun panelUsesFixedTonesOfTheWallpaper() {
        assertEquals(Color(0xFF723523), panel.background)
        assertEquals(Color(0xFFFFDBD1), panel.content)
        assertEquals(GreenPanel.failure, panel.failure)
    }

    @Test fun panelTextAndFailuresAreReadable() {
        listOf(panel.content, panel.secondary, panel.failure).forEach {
            val contrast = (it.luminance() + 0.05f) / (panel.background.luminance() + 0.05f)
            assertTrue("$it: $contrast", contrast >= 4.5f)
        }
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
