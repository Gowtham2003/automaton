package com.gowthamg.automaton.phone

import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import com.gowthamg.automaton.model.PhoneSetting

/*
 * How each setting is kept, raw, so that it comes back exactly:
 *  Do Not Disturb  "off", "priority", "alarms" or "none"
 *  sound mode      "normal", "vibrate" or "silent"
 *  volumes         the stream's step
 *  brightness      "auto", or "manual:" and Android's value from 1 to 255
 *  screen timeout  milliseconds
 *  torch           "on" or "off"
 */

/** Turns the first flash on or off. Android turns it off again if Automaton stops running. */
internal fun Context.setTorch(on: Boolean) {
    val cameras = getSystemService(CameraManager::class.java)
    val withFlash = cameras.cameraIdList.firstOrNull {
        cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }
    cameras.setTorchMode(checkNotNull(withFlash) { "This phone has no torch" }, on)
}

private val FILTERS = mapOf(
    "off" to NotificationManager.INTERRUPTION_FILTER_ALL,
    "priority" to NotificationManager.INTERRUPTION_FILTER_PRIORITY,
    "alarms" to NotificationManager.INTERRUPTION_FILTER_ALARMS,
    "none" to NotificationManager.INTERRUPTION_FILTER_NONE
)

private val MODES = mapOf(
    "normal" to AudioManager.RINGER_MODE_NORMAL,
    "vibrate" to AudioManager.RINGER_MODE_VIBRATE,
    "silent" to AudioManager.RINGER_MODE_SILENT
)

private val PhoneSetting.stream
    get() = when (this) {
        PhoneSetting.VOLUME_MEDIA -> AudioManager.STREAM_MUSIC
        PhoneSetting.VOLUME_RING -> AudioManager.STREAM_RING
        PhoneSetting.VOLUME_NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
        else -> AudioManager.STREAM_ALARM
    }

class AndroidPhoneStates(private val context: Context, private val sdk: Int = Build.VERSION.SDK_INT) : PhoneStates {

    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)
    private val resolver get() = context.contentResolver

    private fun system(name: String) = Settings.System.getInt(resolver, name)

    override fun read(setting: PhoneSetting): String? = when (setting) {
        // From Android 15 an app has its own switch, whose state the filter doesn't tell
        PhoneSetting.DO_NOT_DISTURB -> if (sdk >= Build.VERSION_CODES.VANILLA_ICE_CREAM) null else
            FILTERS.entries.firstOrNull { it.value == notifications.currentInterruptionFilter }?.key
        PhoneSetting.SOUND_MODE -> MODES.entries.first { it.value == audio.ringerMode }.key
        PhoneSetting.VOLUME_MEDIA, PhoneSetting.VOLUME_RING, PhoneSetting.VOLUME_NOTIFICATION,
        PhoneSetting.VOLUME_ALARM -> audio.getStreamVolume(setting.stream).toString()
        PhoneSetting.BRIGHTNESS ->
            if (system(Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
                "auto"
            } else "manual:${system(Settings.System.SCREEN_BRIGHTNESS)}"
        PhoneSetting.SCREEN_TIMEOUT -> system(Settings.System.SCREEN_OFF_TIMEOUT).toString()
        PhoneSetting.TORCH -> null
    }

    override fun write(setting: PhoneSetting, value: String) {
        when (setting) {
            PhoneSetting.DO_NOT_DISTURB -> {
                check(notifications.isNotificationPolicyAccessGranted) { "No Do Not Disturb access" }
                notifications.setInterruptionFilter(FILTERS.getValue(value))
            }
            PhoneSetting.SOUND_MODE -> audio.ringerMode = MODES.getValue(value)
            PhoneSetting.VOLUME_MEDIA, PhoneSetting.VOLUME_RING, PhoneSetting.VOLUME_NOTIFICATION,
            PhoneSetting.VOLUME_ALARM -> audio.setStreamVolume(setting.stream, value.toInt(), 0)
            PhoneSetting.BRIGHTNESS -> {
                val manual = value.removePrefix("manual:").toIntOrNull()
                Settings.System.putInt(
                    resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    if (manual == null) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                    else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                if (manual != null) Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, manual)
            }
            PhoneSetting.SCREEN_TIMEOUT ->
                Settings.System.putInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, value.toInt())
            PhoneSetting.TORCH -> context.setTorch(value == "on")
        }
    }

    override fun isDndOn(): Boolean = notifications.currentInterruptionFilter.let {
        it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }
}
