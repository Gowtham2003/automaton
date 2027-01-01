package com.gowthamg.automaton.phone

import android.content.Context
import android.provider.Settings
import com.gowthamg.automaton.script.ScreenPhone
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The value of Android's brightness setting (1 to 255) with the system slider at [percent]. The slider isn't linear
 * in it: this is the curve Android's settings use (BrightnessUtils in AOSP).
 */
fun brightnessSetting(percent: Int): Int {
    require(percent in 0..100) { BAD_BRIGHTNESS }
    val position = percent / 100.0
    val linear = if (position <= 0.5) (position / 0.5).pow(2) else exp((position - 0.55991073) / 0.17883277) + 0.28466892
    return (1 + 254 * linear.coerceIn(0.0, 12.0) / 12).roundToInt()
}

/**
 * Where the system slider is for a brightness [setting]: the percent whose setting is nearest, so that one that
 * [brightnessSetting] gave comes back exactly.
 */
fun brightnessPercent(setting: Int): Int = (0..100).minBy { abs(brightnessSetting(it) - setting) }

private const val BAD_BRIGHTNESS = "The brightness must be from 0 to 100, or \"auto\""

/** For `setScreenTimeout`: [seconds] as Android stores it. */
fun timeoutMillis(seconds: Any?): Int {
    val value = (seconds as? Number)?.toDouble()
    require(value != null && value >= 1 && value <= Int.MAX_VALUE / 1000) {
        "The screen timeout must be a number of seconds, at least 1"
    }
    return (value * 1000).toInt()
}

/** Android's screen timeout as `setScreenTimeout` takes it. Some phones store "never" as a negative number. */
fun timeoutSeconds(millis: Int): Int =
    if (millis < 0) Int.MAX_VALUE / 1000 else (millis / 1000).coerceIn(1, Int.MAX_VALUE / 1000)

/** Main thread only. */
class AndroidScreen(private val context: Context) : ScreenPhone {

    /** A percent of the system's slider, or "auto". */
    override fun getBrightness(): Any {
        val resolver = context.contentResolver
        val mode = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        if (mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) return "auto"
        return brightnessPercent(Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS))
    }

    override fun getScreenTimeout(): Int =
        timeoutSeconds(Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT))

    /** [value] is a percent of the system's slider, which turns automatic brightness off, or "auto". */
    override fun setBrightness(value: Any?) {
        val setting = if (value == "auto") null else {
            brightnessSetting(requireNotNull(value as? Number) { BAD_BRIGHTNESS }.toDouble().roundToInt())
        }
        checkCanWriteSettings()
        val resolver = context.contentResolver
        Settings.System.putInt(
            resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (setting == null) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        if (setting != null) Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, setting)
    }

    override fun setScreenTimeout(seconds: Any?) {
        val millis = timeoutMillis(seconds)
        checkCanWriteSettings()
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, millis)
    }

    private fun checkCanWriteSettings() = check(Settings.System.canWrite(context)) {
        "Changing the screen needs permission to modify system settings. Allow it for Automaton in Android's " +
            "settings: search there for \"modify system settings\""
    }
}
