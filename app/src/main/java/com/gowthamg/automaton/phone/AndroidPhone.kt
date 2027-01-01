package com.gowthamg.automaton.phone

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.os.VibrationEffect
import android.widget.Toast
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.log.PLAYGROUND
import com.gowthamg.automaton.log.requestDetail
import com.gowthamg.automaton.log.requestText
import com.gowthamg.automaton.model.NewEvent
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.net.RequestInfo
import com.gowthamg.automaton.script.Phone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The [Phone] of one run. What the service or the run has to do is passed in. */
class AndroidPhone(
    private val context: Context,
    private val scope: CoroutineScope,
    private val actions: ScriptActions = ScriptActions(context),
    private val onToast: ((String) -> Unit)? = null,
    private val onNotify: ((title: String, body: String, id: String?, url: String?) -> Unit)? = null,
    private val onRemoveNotification: ((id: String) -> Unit)? = null,
    private val onAlarm: ((title: String, body: String) -> Unit)? = null,
    private val onWidgetText: ((String) -> Unit)? = null,
    /** Takes a routine's ID or name, and throws if it can't be run. */
    private val onRunRoutine: ((String) -> Unit)? = null,
    /** Returns the button that was tapped, or null without an answer. */
    private val onAsk: (suspend (question: String, text: String, buttons: List<String>) -> String?)? = null,
    /** Returns the typed reply, or null without one. */
    private val onAskText: (suspend (question: String, text: String) -> String?)? = null,
    /** Who the debug log says this run is of. */
    private val logRoutine: String = PLAYGROUND
) : Phone {

    override fun toast(text: String) {
        if (onToast != null) {
            onToast.invoke(text)
        } else {
            scope.launch(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
        }
    }

    override fun notify(title: String, body: String, id: String?, url: String?) {
        onNotify?.invoke(title, body, id, url)
    }

    override fun removeNotification(id: String) {
        onRemoveNotification?.invoke(id)
    }

    override fun alarm(title: String, body: String) {
        onAlarm?.invoke(title, body)
    }

    override fun vibrate(ms: Long) =
        context.vibrator().vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))

    override fun torch(on: Boolean) = actions.torch(on)
    override fun copyText(text: String) = actions.copyText(text)
    override fun mediaControl(action: String) = actions.mediaControl(action)
    override fun setVolume(percent: Double, stream: String) = actions.setVolume(percent, stream)
    override fun setSoundMode(mode: String) = actions.setSoundMode(mode)
    override fun setDoNotDisturb(on: Boolean) = actions.setDoNotDisturb(on)
    override fun setBrightness(value: Any?) = actions.setBrightness(value)
    override fun setScreenTimeout(seconds: Any?) = actions.setScreenTimeout(seconds)
    override fun getVolume(stream: String) = actions.getVolume(stream)
    override fun getSoundMode() = actions.getSoundMode()
    override fun getDoNotDisturb() = actions.getDoNotDisturb()
    override fun getBrightness() = actions.getBrightness()
    override fun getScreenTimeout() = actions.getScreenTimeout()
    override fun calendarEvents(hours: Int) = context.upcomingEvents(hours)

    override fun addEvent(event: NewEvent) = context.insertEvent(event)

    override fun wifiName() = actions.wifiName()
    override fun openUrl(url: String, scope: CoroutineScope) = actions.openUrl(url, scope)
    override fun openApp(app: String, scope: CoroutineScope) = actions.openApp(app, scope)

    override fun runRoutine(routine: String) {
        onRunRoutine?.invoke(routine)
    }

    override fun showOnWidget(text: String): Boolean {
        val show = onWidgetText ?: return false
        show(text)
        return true
    }

    override fun deviceInfo(): JSONObject {
        val (battery, source) = context.currentPower()
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = networkTypeOf(cm.activeNetwork?.let { cm.getNetworkCapabilities(it) })
        // A VPN that leaves Automaton out isn't its active network
        @Suppress("DEPRECATION")
        val vpn = cm.allNetworks.any {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
        return JSONObject()
            .put("battery", battery)
            .put("network", network)
            .put("charging", source != null)
            .putOpt("powerSource", source?.takeIf { it != PlugType.ANY }?.key)
            .put("screenOn", context.getSystemService(PowerManager::class.java).isInteractive)
            .put("headphones", context.hasHeadphonesNow())
            .put("vpn", vpn)
    }

    override suspend fun speak(text: String) = withContext(Dispatchers.Main) { actions.speak(text) }

    override fun logRequest(info: RequestInfo) {
        // Called in the middle of a download, which it must not fail
        runCatching { Logs.get()?.add(logRoutine, "get", requestText(info), requestDetail(info)) }
    }

    override suspend fun setWallpaper(url: String, screen: WallpaperScreen, permissions: Permissions?) {
        val name = screen.name.lowercase()
        try {
            context.setWallpaper(url, screen, permissions, ::logRequest)
        } catch (e: Exception) {
            Logs.get()?.add(logRoutine, "wallpaper", "$name not set")
            throw e
        }
        Logs.get()?.add(logRoutine, "wallpaper", "$name set")
    }

    override suspend fun nowPlaying(): JSONObject? = withContext(Dispatchers.Main) { actions.nowPlaying() }

    override suspend fun ask(question: String, text: String, buttons: List<String>): String? =
        withContext(Dispatchers.Main) { onAsk?.invoke(question, text, buttons) }

    override suspend fun askText(question: String, text: String): String? =
        withContext(Dispatchers.Main) { onAskText?.invoke(question, text) }
}
