package com.gowthamg.automaton.script

import com.gowthamg.automaton.model.NewEvent
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.net.RequestInfo
import kotlinx.coroutines.CoroutineScope
import org.json.JSONArray
import org.json.JSONObject

/** A routine's own `storage`. */
interface ScriptStorage {
    suspend fun get(key: String): String?
    suspend fun set(key: String, value: String)
    suspend fun delete(key: String)
    /** Sorted. */
    suspend fun keys(): List<String>
}

/** What script functions do outside the sandbox. */
interface Phone {
    fun toast(text: String)
    /** The events going on now or starting in the next [hours]. Not for the main thread. */
    fun calendarEvents(hours: Int): JSONArray
    /** Not for the main thread. */
    fun addEvent(event: NewEvent)
    /** With an [id], replaces this routine's notification with the same one. Tapping it opens [url], if there is one. */
    fun notify(title: String, body: String, id: String?, url: String?)
    /** Does nothing if there is no notification with this [id]. */
    fun removeNotification(id: String)
    fun alarm(title: String, body: String)
    fun vibrate(ms: Long)
    fun torch(on: Boolean)
    fun copyText(text: String)
    fun mediaControl(action: String)
    fun setVolume(percent: Double, stream: String)
    fun setSoundMode(mode: String)
    fun setDoNotDisturb(on: Boolean)
    fun setBrightness(value: Any?)
    fun setScreenTimeout(seconds: Any?)
    fun getVolume(stream: String): Number
    fun getSoundMode(): String
    fun getDoNotDisturb(): Boolean
    /** A percent, or "auto". */
    fun getBrightness(): Any
    /** In seconds. */
    fun getScreenTimeout(): Int
    fun wifiName(): String?
    /** Opening takes a moment, which [scope], the run's, waits for. */
    fun openUrl(url: String, scope: CoroutineScope)
    fun openApp(app: String, scope: CoroutineScope)
    fun runRoutine(routine: String)
    /** False if this run has no widget. */
    fun showOnWidget(text: String): Boolean
    fun deviceInfo(): JSONObject
    suspend fun speak(text: String)
    /** For the debug log. */
    fun logRequest(info: RequestInfo) {}
    /** Downloads the image at [url], checking each address against [permissions]. */
    suspend fun setWallpaper(url: String, screen: WallpaperScreen, permissions: Permissions?)
    suspend fun nowPlaying(): JSONObject?
    /** The button that was tapped, or null without an answer. */
    suspend fun ask(question: String, text: String, buttons: List<String>): String?
    /** The typed reply, or null without one. */
    suspend fun askText(question: String, text: String): String?
}
