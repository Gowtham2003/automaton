package com.gowthamg.automaton.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.gowthamg.automaton.R

/** Slightly narrow, so that long automation names fit. */
@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: FontWeight) = Font(
    R.font.bricolage_grotesque,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.width(92f))
)

private val Bricolage = FontFamily(bricolage(FontWeight.SemiBold), bricolage(FontWeight.Bold))

private fun title(size: TextUnit, lineHeight: TextUnit, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = Bricolage, fontWeight = weight, fontSize = size, lineHeight = lineHeight)

private val Default = Typography()

/** Bricolage Grotesque for names and titles; the system font for everything that is read. */
internal val AutomatonTypography = Typography(
    // Material's wide letter spacing looks loose next to the narrow titles
    bodyLarge = Default.bodyLarge.copy(letterSpacing = 0.sp),
    bodyMedium = Default.bodyMedium.copy(letterSpacing = 0.sp),
    headlineLarge = title(34.sp, 38.sp, FontWeight.Bold),
    headlineMedium = title(28.sp, 32.sp, FontWeight.Bold),
    headlineSmall = title(24.sp, 30.sp),
    titleLarge = title(24.sp, 30.sp, FontWeight.Bold),
    titleMedium = title(18.sp, 23.sp),
    titleSmall = title(16.sp, 21.sp)
)
