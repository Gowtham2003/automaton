package com.gowthamg.automaton

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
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

/** These reach files or parts of apps that a link in a browser can't. */
private val BLOCKED_SCHEMES = setOf("file", "content", "intent", "android-app", "javascript", "data")

/**
 * The scheme of an address to open, which can also be an app's own kind of link, such as `geo:` or `spotify:`.
 * [function] is who the refusal is from.
 */
fun linkScheme(url: String, function: String = "apps.openUrl"): String {
    val scheme = Regex("([A-Za-z][A-Za-z0-9+.-]*):.+").matchEntire(url.trim())?.groupValues?.get(1)?.lowercase()
    requireNotNull(scheme) { "$function() needs a full address, such as https://example.com" }
    require(scheme !in BLOCKED_SCHEMES) { "$function() can't open $scheme: links" }
    return scheme
}

/** The name of an app, or null if it isn't installed or Android hides it from Automaton. */
fun Context.appLabel(packageName: String): String? = try {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
} catch (_: PackageManager.NameNotFoundException) {
    null
}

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

/**
 * What scripts can do on the phone beyond showing messages. Problems are exceptions with a message
 * for the user. Main thread only.
 */
class ScriptActions(private val context: Context) {

    private val openMutex = Mutex()

    fun copyText(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Automaton", text))
    }

    /** Android passes it to whichever app last played, as it does the button on a headset. */
    fun mediaControl(action: String) {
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
    fun nowPlaying(): JSONObject? {
        check(NotificationListener.isAllowed(context)) {
            "media.nowPlaying() needs notification access. Allow it in Android's settings: " +
                "search there for \"notification access\""
        }
        // Android lists the most relevant first
        val sessions = context.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(NotificationListener.component(context))
        val session = sessions.firstOrNull { it.isPlaying }
            ?: sessions.firstOrNull { it.metadata != null }
            ?: return null
        val metadata = session.metadata
        fun read(vararg keys: String) =
            keys.firstNotNullOfOrNull { metadata?.getString(it)?.takeIf(String::isNotBlank) }.orEmpty()
        return JSONObject()
            .put("app", context.appLabel(session.packageName) ?: session.packageName)
            .put("title", read(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
            .put("artist", read(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST))
            .put("playing", session.isPlaying)
    }

    private val MediaController.isPlaying get() = playbackState?.state == PlaybackState.STATE_PLAYING

    private fun streamId(stream: String) =
        requireNotNull(STREAMS[stream]) { "Unknown volume \"$stream\". Use ${STREAMS.keys.joinToString()}" }

    fun getVolume(stream: String): Number {
        val id = streamId(stream)
        val audio = context.getSystemService(AudioManager::class.java)
        return volumePercent(audio.getStreamVolume(id), audio.getStreamMaxVolume(id))
    }

    fun getSoundMode(): String {
        val ringerMode = context.getSystemService(AudioManager::class.java).ringerMode
        return SOUND_MODES.entries.first { it.value == ringerMode }.key
    }

    /** Whether anything is turned on, by the user or an app. Reading it needs no access. */
    fun getDoNotDisturb(): Boolean =
        context.getSystemService(NotificationManager::class.java).currentInterruptionFilter.let {
            it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }

    /** A percent of the system's slider, or "auto". */
    fun getBrightness(): Any {
        val resolver = context.contentResolver
        val mode = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        if (mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) return "auto"
        return brightnessPercent(Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS))
    }

    fun getScreenTimeout(): Int =
        timeoutSeconds(Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT))

    /** Null without Wi-Fi, and when Android doesn't let Automaton read the name. */
    fun wifiName(): String? {
        @Suppress("DEPRECATION") // The replacement only tells a network callback
        val raw = context.applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid
        // Some phones give 0x without a network; a network of that name would be in quotes
        return ssidName(raw.takeUnless { it == "0x" }).ifEmpty { null }
    }

    fun setVolume(percent: Number, stream: String) {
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
    fun setSoundMode(mode: String) {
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
    fun setDoNotDisturb(on: Boolean) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        check(notifications.isNotificationPolicyAccessGranted) { NO_DND_ACCESS }
        notifications.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
        )
    }

    /** [value] is a percent of the system's slider, which turns automatic brightness off, or "auto". */
    fun setBrightness(value: Any?) {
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

    fun setScreenTimeout(seconds: Any?) {
        val millis = timeoutMillis(seconds)
        checkCanWriteSettings()
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, millis)
    }

    private fun checkCanWriteSettings() = check(Settings.System.canWrite(context)) {
        "Changing the screen needs permission to modify system settings. Allow it for Automaton in Android's " +
            "settings: search there for \"modify system settings\""
    }

    /** Android turns it off again if Automaton stops running. */
    fun torch(on: Boolean) {
        val cameras = context.getSystemService(CameraManager::class.java)
        try {
            val withFlash = cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cameras.setTorchMode(checkNotNull(withFlash) { "This phone has no torch" }, on)
        } catch (_: CameraAccessException) {
            error("The torch can't be used while the camera is in use")
        }
    }

    /** Returns once everything has been said. */
    suspend fun speak(text: String) {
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

    /** Opens it the way a browser opens a link, so only what apps offer to websites. */
    fun openUrl(url: String, scope: CoroutineScope) {
        val scheme = linkScheme(url)
        val uri = Uri.parse(url.trim()).normalizeScheme()
        val name = if (scheme == "http" || scheme == "https") uri.host ?: url else url
        open(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE), name, scope)
    }

    /** [app] is a package name, or the name shown under the app's icon. */
    fun openApp(app: String, scope: CoroutineScope) {
        val packages = context.packageManager
        val intent = packages.getLaunchIntentForPackage(app) ?: packages
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .firstOrNull { it.loadLabel(packages).toString().equals(app.trim(), ignoreCase = true) }
            ?.let { packages.getLaunchIntentForPackage(it.activityInfo.packageName) }
        requireNotNull(intent) { "There is no app called \"$app\"" }
        open(intent, intent.component?.packageName?.let { context.appLabel(it) } ?: app, scope)
    }

    /**
     * Android silently ignores activities started in the background, except shortly after the user
     * did something. [OpenActivity] tells whether it was allowed; if not, show a notification to tap.
     * Cancelling [scope] gives up on it.
     */
    private fun open(target: Intent, name: String, scope: CoroutineScope) {
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        scope.launch {
            openMutex.withLock {
                val request = OpenActivity.Request(target)
                OpenActivity.request = request
                val wasAllowed = try {
                    context.startActivity(
                        Intent(context, OpenActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    )
                    withTimeoutOrNull(OPEN_WAIT_MS) { request.started.await() } != null
                } finally {
                    // If it starts later after all, it must not open the target
                    OpenActivity.request = null
                }
                if (!wasAllowed) offerToOpen(target, name)
            }
        }
    }

    private fun offerToOpen(target: Intent, name: String) {
        val id = AutomationService.nextNotificationId()
        val notification = Notification.Builder(context, AutomationService.ALERTS_CHANNEL_ID)
            .setContentTitle("Open $name")
            .setContentText("Tap to open it")
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand_green))
            .setContentIntent(PendingIntent.getActivity(context, id, target, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    private companion object {
        const val NO_DND_ACCESS = "Automaton needs Do Not Disturb access for this. Allow it in Android's settings: " +
            "search there for \"Do Not Disturb access\""
        const val OPEN_WAIT_MS = 1_500L
        const val SPEECH_START_MS = 10_000L
        const val SPEECH_MAX_MS = 4 * 60_000L
    }
}

/** Shows nothing; opens the target of [request]. See [ScriptActions.openUrl]. Main thread only. */
class OpenActivity : Activity() {

    class Request(val target: Intent) {
        val started = CompletableDeferred<Unit>()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request?.let {
            request = null
            it.started.complete(Unit)
            try {
                startActivity(it.target)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "No app can open this", Toast.LENGTH_SHORT).show()
            } catch (_: SecurityException) {
                Toast.makeText(this, "That app doesn't allow being opened", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }

    companion object {
        /** Kept here rather than in the intent, so that nothing else can choose the target. */
        var request: Request? = null
    }
}
