package com.gowthamg.automaton.phone

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.KeyEvent
import com.gowthamg.automaton.NotificationListener
import com.gowthamg.automaton.script.SoundPhone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.math.roundToInt

private val STREAMS = mapOf(
    "media" to AudioManager.STREAM_MUSIC,
    "ring" to AudioManager.STREAM_RING,
    "notification" to AudioManager.STREAM_NOTIFICATION,
    "alarm" to AudioManager.STREAM_ALARM
)

private val SOUND_MODES = mapOf(
    "normal" to AudioManager.RINGER_MODE_NORMAL,
    "vibrate" to AudioManager.RINGER_MODE_VIBRATE,
    "silent" to AudioManager.RINGER_MODE_SILENT
)

private val MEDIA_KEYS = mapOf(
    "play" to KeyEvent.KEYCODE_MEDIA_PLAY,
    "pause" to KeyEvent.KEYCODE_MEDIA_PAUSE,
    "next" to KeyEvent.KEYCODE_MEDIA_NEXT,
    "previous" to KeyEvent.KEYCODE_MEDIA_PREVIOUS
)

/** The volume step for [percent], where 0 is as quiet as Android allows. */
fun volumeStep(percent: Number, min: Int, max: Int): Int {
    require(percent.toDouble() in 0.0..100.0) { "The volume must be from 0 to 100" }
    return (max * percent.toDouble() / 100.0).roundToInt().coerceIn(min, max)
}

/**
 * What [volumeStep] turns back into [step], for any [max] up to 1000. A whole number where one does that; some
 * phones have more than 100 steps (MIUI's media volume has 150), where others need a decimal.
 */
fun volumePercent(step: Int, max: Int): Number {
    val exact = (step * 100.0 / max).coerceIn(0.0, 100.0)
    val whole = exact.roundToInt()
    return if ((max * whole / 100.0).roundToInt() == step) whole else (exact * 10).roundToInt() / 10.0
}

/** Main thread only, apart from the suspending functions, which go there themselves. */
class AndroidSound(private val context: Context) : SoundPhone {

    /** Android passes it to whichever app last played, as it does the button on a headset. */
    override fun mediaControl(action: String) {
        val key = requireNotNull(MEDIA_KEYS[action]) {
            "Unknown media action \"$action\". Use ${MEDIA_KEYS.keys.joinToString()}"
        }
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    /**
     * What is playing, or else paused, or null if no app has either. Notification access is enough for this, even
     * while [NotificationListener] is unbound.
     */
    override suspend fun nowPlaying(): JSONObject? = withContext(Dispatchers.Main) {
        check(NotificationListener.isAllowed(context)) {
            "media.nowPlaying() needs notification access. Allow it in Android's settings: " +
                "search there for \"notification access\""
        }
        // Android lists the most relevant first
        val sessions = context.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(NotificationListener.component(context))
        val session = sessions.firstOrNull { it.isPlaying }
            ?: sessions.firstOrNull { it.metadata != null }
            ?: return@withContext null
        val metadata = session.metadata
        fun read(vararg keys: String) =
            keys.firstNotNullOfOrNull { metadata?.getString(it)?.takeIf(String::isNotBlank) }.orEmpty()
        JSONObject()
            .put("app", context.appLabel(session.packageName) ?: session.packageName)
            .put("title", read(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
            .put("artist", read(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST))
            .put("playing", session.isPlaying)
    }

    private val MediaController.isPlaying get() = playbackState?.state == PlaybackState.STATE_PLAYING

    private fun streamId(stream: String) =
        requireNotNull(STREAMS[stream]) { "Unknown volume \"$stream\". Use ${STREAMS.keys.joinToString()}" }

    override fun getVolume(stream: String): Number {
        val id = streamId(stream)
        val audio = context.getSystemService(AudioManager::class.java)
        return volumePercent(audio.getStreamVolume(id), audio.getStreamMaxVolume(id))
    }

    override fun getSoundMode(): String {
        val ringerMode = context.getSystemService(AudioManager::class.java).ringerMode
        return SOUND_MODES.entries.first { it.value == ringerMode }.key
    }

    /** Whether anything is turned on, by the user or an app. Reading it needs no access. */
    override fun getDoNotDisturb(): Boolean =
        context.getSystemService(NotificationManager::class.java).currentInterruptionFilter.let {
            it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }

    override fun setVolume(percent: Double, stream: String) {
        val id = streamId(stream)
        val audio = context.getSystemService(AudioManager::class.java)
        val step = volumeStep(percent, audio.getStreamMinVolume(id), audio.getStreamMaxVolume(id))
        // Writing the same step back still counts as a change, which Android refuses on a silent phone
        if (audio.getStreamVolume(id) == step) return
        try {
            audio.setStreamVolume(id, step, 0)
        } catch (_: SecurityException) {
            error("Android doesn't let Automaton change the $stream volume while it would affect Do Not Disturb")
        }
    }

    /** Android turns Do Not Disturb on for silent and off for the others, so it needs the same access. */
    override fun setSoundMode(mode: String) {
        val ringerMode =
            requireNotNull(SOUND_MODES[mode]) { "Unknown sound mode \"$mode\". Use ${SOUND_MODES.keys.joinToString()}" }
        try {
            context.getSystemService(AudioManager::class.java).ringerMode = ringerMode
        } catch (_: SecurityException) {
            error(NO_DND_ACCESS)
        }
    }

    /**
     * What still gets through is what the user chose in Android's settings. Since Android 15 this is Automaton's
     * own switch: turning it off leaves on what the user or another app turned on.
     */
    override fun setDoNotDisturb(on: Boolean) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        check(notifications.isNotificationPolicyAccessGranted) { NO_DND_ACCESS }
        notifications.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        )
    }

    /** Returns once everything has been said. */
    override suspend fun speak(text: String) = withContext(Dispatchers.Main) {
        val ready = CompletableDeferred<Int>()
        val done = CompletableDeferred<Boolean>()
        val speech = TextToSpeech(context) { ready.complete(it) }
        try {
            val status = withTimeoutOrNull(SPEECH_START_MS) { ready.await() }
            check(status == TextToSpeech.SUCCESS) { "Text-to-speech isn't available on this phone" }
            speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { done.complete(true) }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) { done.complete(false) }
                override fun onStop(id: String?, interrupted: Boolean) { done.complete(true) }
            })
            val short = text.take(TextToSpeech.getMaxSpeechInputLength())
            check(speech.speak(short, TextToSpeech.QUEUE_FLUSH, null, "automaton") == TextToSpeech.SUCCESS &&
                withTimeoutOrNull(SPEECH_MAX_MS) { done.await() } == true) { "The text couldn't be spoken" }
        } finally {
            // The run may be over before everything was said
            speech.stop()
            speech.shutdown()
        }
    }

    private companion object {
        const val NO_DND_ACCESS = "Automaton needs Do Not Disturb access for this. Allow it in Android's settings: " +
            "search there for \"Do Not Disturb access\""
        const val SPEECH_START_MS = 10_000L
        const val SPEECH_MAX_MS = 4 * 60_000L
    }
}
