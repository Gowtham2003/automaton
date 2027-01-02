package com.gowthamg.automaton.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val Marigold = Color(0xFFFFC24A)
private val OnMarigold = Color(0xFF2A1B00)

internal val LightColors = lightColorScheme(
    primary = Color(0xFF00594C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBFE9DC),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFE5DC),
    onSecondaryContainer = Color(0xFF0B1F19),
    tertiary = Color(0xFF7A5600),
    onTertiary = Color.White,
    tertiaryContainer = Marigold,
    onTertiaryContainer = OnMarigold,
    error = Color(0xFFA8261B),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD4),
    onErrorContainer = Color(0xFF410001),
    background = Color(0xFFF1F5F2),
    onBackground = Color(0xFF17201C),
    surface = Color(0xFFF1F5F2),
    onSurface = Color(0xFF17201C),
    surfaceVariant = Color(0xFFDCE5E0),
    onSurfaceVariant = Color(0xFF434F49),
    outline = Color(0xFF6F7C75),
    outlineVariant = Color(0xFFC3CEC8),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFCFA),
    surfaceContainer = Color(0xFFE8EEEA),
    surfaceContainerHigh = Color(0xFFE3EAE6),
    surfaceContainerHighest = Color(0xFFDDE6E1)
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF86D6C1),
    onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF00473B),
    onPrimaryContainer = Color(0xFFBFE9DC),
    secondary = Color(0xFFB1CCC2),
    onSecondary = Color(0xFF1D352D),
    secondaryContainer = Color(0xFF334B43),
    onSecondaryContainer = Color(0xFFCFE5DC),
    tertiary = Marigold,
    onTertiary = OnMarigold,
    tertiaryContainer = Marigold,
    onTertiaryContainer = OnMarigold,
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF690003),
    errorContainer = Color(0xFF8C1D13),
    onErrorContainer = Color(0xFFFFDAD4),
    background = Color(0xFF0F1A17),
    onBackground = Color(0xFFDEE5E0),
    surface = Color(0xFF0F1A17),
    onSurface = Color(0xFFDEE5E0),
    surfaceVariant = Color(0xFF3A4641),
    onSurfaceVariant = Color(0xFFB9C5BF),
    outline = Color(0xFF84908A),
    outlineVariant = Color(0xFF3A4641),
    surfaceContainerLowest = Color(0xFF0A1411),
    surfaceContainerLow = Color(0xFF15211D),
    surfaceContainer = Color(0xFF1A2723),
    surfaceContainerHigh = Color(0xFF22302B),
    surfaceContainerHighest = Color(0xFF2B3A35)
)

/** The dark panel behind the setup screen's header and script output. The same in light and dark themes. */
class PanelColors(
    val background: Color,
    val content: Color,
    val secondary: Color,
    val failure: Color
)

internal val GreenPanel = PanelColors(
    background = Color(0xFF00473B),
    content = Color.White,
    secondary = Color(0xFFBFE9DC),
    failure = Color(0xFFFFA494)
)

/**
 * Takes fixed tones of the wallpaper's palette. The scheme's own roles won't do: with some of Android's
 * colour styles, a dark scheme's primary container is light.
 */
internal fun wallpaperPanel(tone30: Color, tone100: Color) = PanelColors(
    background = tone30,
    content = tone100,
    secondary = tone100.copy(alpha = 0.85f).compositeOver(tone30),
    failure = GreenPanel.failure
)

/** A wallpaper must not change what failure looks like. */
internal fun ColorScheme.keepingErrors(ours: ColorScheme) = copy(
    error = ours.error,
    onError = ours.onError,
    errorContainer = ours.errorContainer,
    onErrorContainer = ours.onErrorContainer
)

class TriggerColors(val container: Color, val content: Color)

internal class TriggerPalette(
    val manual: TriggerColors,
    val share: TriggerColors,
    val time: TriggerColors,
    val sun: TriggerColors,
    val repeat: TriggerColors,
    val start: TriggerColors,
    val network: TriggerColors,
    val wifi: TriggerColors,
    val battery: TriggerColors,
    val charger: TriggerColors,
    val headphones: TriggerColors,
    val vpn: TriggerColors,
    val usb: TriggerColors,
    val screen: TriggerColors,
    val bluetooth: TriggerColors,
    val nfc: TriggerColors,
    val notification: TriggerColors,
    val calendar: TriggerColors,
    val sms: TriggerColors
)

/**
 * Turns this colour's hue towards [seed]'s, half of the way and at most 15 degrees, so that it suits a
 * wallpaper without stopping being its own colour. Lightness stays, so text stays as readable.
 */
internal fun Color.harmonizedWith(seed: Color): Color {
    val own = convert(ColorSpaces.Oklab)
    val other = seed.convert(ColorSpaces.Oklab)
    // Grey has no hue to turn towards, as with the monochrome colour style
    if (hypot(other.green, other.blue) < 0.02f) return this
    val from = atan2(own.blue, own.green)
    // The shorter way around the circle
    val apart = atan2(sin(atan2(other.blue, other.green) - from), cos(atan2(other.blue, other.green) - from))
    val limit = (PI / 12).toFloat()
    val to = from + (apart / 2).coerceIn(-limit, limit)
    val chroma = hypot(own.green, own.blue)
    return Color(own.red, chroma * cos(to), chroma * sin(to), alpha, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

internal fun TriggerPalette.harmonizedWith(seed: Color): TriggerPalette {
    fun TriggerColors.turned() = TriggerColors(container.harmonizedWith(seed), content.harmonizedWith(seed))
    return TriggerPalette(
        manual = manual.turned(), share = share.turned(), time = time.turned(), sun = sun.turned(),
        repeat = repeat.turned(), start = start.turned(), network = network.turned(), wifi = wifi.turned(),
        battery = battery.turned(), charger = charger.turned(), headphones = headphones.turned(),
        vpn = vpn.turned(), usb = usb.turned(), screen = screen.turned(), bluetooth = bluetooth.turned(),
        nfc = nfc.turned(), notification = notification.turned(), calendar = calendar.turned(), sms = sms.turned()
    )
}

internal val LightTriggers = TriggerPalette(
    manual = TriggerColors(Color(0xFFB5ECEF), Color(0xFF00383C)),
    share = TriggerColors(Color(0xFFE6EA9C), Color(0xFF3A3F00)),
    time = TriggerColors(Color(0xFFFFDF9E), Color(0xFF4D3500)),
    sun = TriggerColors(Color(0xFFFFEE8C), Color(0xFF453A00)),
    repeat = TriggerColors(Color(0xFFFFD7EC), Color(0xFF5E1240)),
    start = TriggerColors(Color(0xFFB4F0CF), Color(0xFF003921)),
    network = TriggerColors(Color(0xFFC9E2FF), Color(0xFF0B3560)),
    wifi = TriggerColors(Color(0xFFFFDBC8), Color(0xFF5A2000)),
    battery = TriggerColors(Color(0xFFCBEBB4), Color(0xFF1E4708)),
    charger = TriggerColors(Color(0xFFE6DBFF), Color(0xFF3D2470)),
    headphones = TriggerColors(Color(0xFFFFD6D6), Color(0xFF641420)),
    vpn = TriggerColors(Color(0xFFC3EBDD), Color(0xFF0A3D31)),
    usb = TriggerColors(Color(0xFFE4E2CB), Color(0xFF3B3A1E)),
    screen = TriggerColors(Color(0xFFD5D9E8), Color(0xFF2A3050)),
    bluetooth = TriggerColors(Color(0xFFCFD8FF), Color(0xFF17286E)),
    nfc = TriggerColors(Color(0xFFEBDCCB), Color(0xFF46301A)),
    notification = TriggerColors(Color(0xFFF6D5FB), Color(0xFF4C1457)),
    calendar = TriggerColors(Color(0xFFDFE8B4), Color(0xFF333D00)),
    sms = TriggerColors(Color(0xFFC6E9F7), Color(0xFF06384A))
)

internal val DarkTriggers = TriggerPalette(
    manual = TriggerColors(Color(0xFF0B5157), Color(0xFFB5ECEF)),
    share = TriggerColors(Color(0xFF4B5100), Color(0xFFE6EA9C)),
    time = TriggerColors(Color(0xFF5A4200), Color(0xFFFFDF9E)),
    sun = TriggerColors(Color(0xFF3B2F5C), Color(0xFFFFE56B)),
    repeat = TriggerColors(Color(0xFF6E2850), Color(0xFFFFD7EC)),
    start = TriggerColors(Color(0xFF0B5536), Color(0xFFB4F0CF)),
    network = TriggerColors(Color(0xFF1D4470), Color(0xFFCFE4FF)),
    wifi = TriggerColors(Color(0xFF7A3510), Color(0xFFFFDBC8)),
    battery = TriggerColors(Color(0xFF2C5714), Color(0xFFCBEBB4)),
    charger = TriggerColors(Color(0xFF4A3580), Color(0xFFE6DBFF)),
    headphones = TriggerColors(Color(0xFF7A2430), Color(0xFFFFD6D6)),
    vpn = TriggerColors(Color(0xFF14574A), Color(0xFFC3EBDD)),
    usb = TriggerColors(Color(0xFF56542F), Color(0xFFE4E2CB)),
    screen = TriggerColors(Color(0xFF454C6B), Color(0xFFDDE1F5)),
    bluetooth = TriggerColors(Color(0xFF2B3C8A), Color(0xFFCFD8FF)),
    nfc = TriggerColors(Color(0xFF5B4632), Color(0xFFEBDCCB)),
    notification = TriggerColors(Color(0xFF63296F), Color(0xFFF6D5FB)),
    calendar = TriggerColors(Color(0xFF47520C), Color(0xFFDFE8B4)),
    sms = TriggerColors(Color(0xFF17536B), Color(0xFFC6E9F7))
)
