package com.gowthamg.automaton.phone

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gowthamg.automaton.engine.TriggerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Really changes the wallpaper of the device it runs on. */
@RunWith(AndroidJUnit4::class)
class WallpaperTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val wallpapers = WallpaperManager.getInstance(context)
    private val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))

    private val picture = ByteArrayOutputStream().also { out ->
        val bitmap = Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(20, 120, 90))
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }.toByteArray()

    init {
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader()
                    val path = input.readLine().orEmpty()
                    while (input.readLine().orEmpty().isNotEmpty()) Unit
                    val body = if ("/text" in path) "not a picture".toByteArray() else picture
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(body)
                }
            }
        }
    }

    @After fun stop() = server.close()

    private fun url(path: String = "picture") = "http://127.0.0.1:${server.localPort}/$path"

    private fun run(script: String): String = runBlocking {
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            val manager = TriggerManager(context, scope)
            try {
                manager.runScript(script).joinToString("\n") { it.text }
            } finally {
                manager.close()
                scope.cancel()
            }
        }
    }

    private fun ids() = wallpapers.getWallpaperId(WallpaperManager.FLAG_SYSTEM) to
        wallpapers.getWallpaperId(WallpaperManager.FLAG_LOCK)

    @Test
    fun eachScreenIsSetByItself() {
        run("await atm.display.setWallpaper('${url()}');")
        val both = ids()
        run("await atm.display.setWallpaper('${url()}', { screen: 'lock' });")
        val lock = ids()
        assertEquals(both.first, lock.first)
        assertNotEquals(both.second, lock.second)
        run("await atm.display.setWallpaper('${url()}', { screen: 'home' });")
        val home = ids()
        assertNotEquals(lock.first, home.first)
        assertEquals(lock.second, home.second)
    }

    @Test
    fun whatIsNotAPictureChangesNothing() {
        val before = ids()
        val result = run("await atm.display.setWallpaper('${url("text")}');")
        assertTrue(result, "didn't give an image" in result)
        assertEquals(before, ids())
    }
}
