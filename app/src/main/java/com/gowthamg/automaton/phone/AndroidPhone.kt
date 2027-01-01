package com.gowthamg.automaton.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.os.VibrationEffect
import com.gowthamg.automaton.log.Logs
import com.gowthamg.automaton.log.requestDetail
import com.gowthamg.automaton.log.requestText
import com.gowthamg.automaton.model.NewEvent
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.PlugType
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.net.RequestInfo
import com.gowthamg.automaton.script.MessagePhone
import com.gowthamg.automaton.script.OpenPhone
import com.gowthamg.automaton.script.Phone
import com.gowthamg.automaton.script.ScreenPhone
import com.gowthamg.automaton.script.SoundPhone
import org.json.JSONObject

/** The [Phone] of one run. */
class AndroidPhone(
    private val context: Context,
    messages: MessagePhone,
    sound: SoundPhone,
    screen: ScreenPhone,
    opener: OpenPhone,
    private val onWidgetText: ((String) -> Unit)?,
    /** Takes a routine's ID or name, and throws if it can't be run. */
    private val onRunRoutine: (String) -> Unit,
    /** Who the debug log says this run is of. */
    private val logRoutine: String
) : Phone, MessagePhone by messages, SoundPhone by sound, ScreenPhone by screen, OpenPhone by opener {

    override fun vibrate(ms: Long) =
        context.vibrator().vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))

    override fun copyText(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Automaton", text))
    }

    /** Android turns it off again if Automaton stops running. */
    override fun torch(on: Boolean) {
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

    /** Null without Wi-Fi, and when Android doesn't let Automaton read the name. */
    override fun wifiName(): String? {
        @Suppress("DEPRECATION") // The replacement only tells a network callback
        val raw = context.applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid
        // Some phones give 0x without a network; a network of that name would be in quotes
        return ssidName(raw.takeUnless { it == "0x" }).ifEmpty { null }
    }

    override fun calendarEvents(hours: Int) = context.upcomingEvents(hours)

    override fun addEvent(event: NewEvent) = context.insertEvent(event)

    override fun runRoutine(routine: String) {
        onRunRoutine(routine)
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
}
