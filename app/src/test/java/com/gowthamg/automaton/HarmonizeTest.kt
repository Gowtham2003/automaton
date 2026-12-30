package com.gowthamg.automaton

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.gowthamg.automaton.ui.theme.harmonizedWith
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.atan2

class HarmonizeTest {
    private fun hue(color: Color): Float {
        val lab = color.convert(ColorSpaces.Oklab)
        return Math.toDegrees(atan2(lab.blue, lab.green).toDouble()).toFloat()
    }

    private fun lightness(color: Color) = color.convert(ColorSpaces.Oklab).red

    private val blueCard = Color(0xFFC9E2FF)

    @Test fun aDistantHueMovesBy15Degrees() {
        val turned = blueCard.harmonizedWith(Color(0xFF8F4C3C))
        assertEquals(15f, kotlin.math.abs(hue(turned) - hue(blueCard)), 1.5f)
        assertEquals(lightness(blueCard), lightness(turned), 0.01f)
    }

    @Test fun aNearHueMovesHalfWay() {
        val seed = Color(0xFF415F91)
        val turned = blueCard.harmonizedWith(seed)
        assertEquals((hue(blueCard) + hue(seed)) / 2, hue(turned), 1.5f)
    }

    @Test fun aGreyWallpaperMovesNothing() {
        listOf(Color.Black, Color.White, Color(0xFF5E5E5E)).forEach {
            assertEquals(blueCard, blueCard.harmonizedWith(it))
        }
    }
}
