package com.gowthamg.automaton.phone

import com.gowthamg.automaton.model.PhoneSetting
import com.gowthamg.automaton.script.ScreenPhone
import com.gowthamg.automaton.script.SoundPhone
import java.util.Locale

// The Phone of a run whose changes are to be put back: notes each setting around the change.

/** Calls [write], which changes [setting], and notes what it was and became. */
fun interface ChangeRecorder {
    fun record(setting: PhoneSetting, write: () -> Unit)
}

class RecordingSound(
    private val sound: SoundPhone,
    private val recorder: ChangeRecorder,
    /** Below Android 15, where turning Do Not Disturb off is a change of the phone's and not only Automaton's. */
    private val dndReadable: Boolean
) : SoundPhone by sound {

    override fun setVolume(percent: Double, stream: String) {
        val setting = PhoneSetting.entries.firstOrNull { it.name == "VOLUME_${stream.uppercase(Locale.ROOT)}" }
        // An unknown stream fails with its own message
        if (setting == null) sound.setVolume(percent, stream)
        else recorder.record(setting) { sound.setVolume(percent, stream) }
    }

    override fun setSoundMode(mode: String) =
        recorder.record(PhoneSetting.SOUND_MODE) { sound.setSoundMode(mode) }

    override fun setDoNotDisturb(on: Boolean) {
        if (!on && !dndReadable) sound.setDoNotDisturb(false)
        else recorder.record(PhoneSetting.DO_NOT_DISTURB) { sound.setDoNotDisturb(on) }
    }
}

class RecordingScreen(private val screen: ScreenPhone, private val recorder: ChangeRecorder) : ScreenPhone by screen {

    override fun setBrightness(value: Any?) =
        recorder.record(PhoneSetting.BRIGHTNESS) { screen.setBrightness(value) }

    override fun setScreenTimeout(seconds: Any?) =
        recorder.record(PhoneSetting.SCREEN_TIMEOUT) { screen.setScreenTimeout(seconds) }
}
