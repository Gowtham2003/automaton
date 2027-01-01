package com.gowthamg.automaton.phone

import com.gowthamg.automaton.model.PermissionDeniedException
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.contains
import com.gowthamg.automaton.net.downloadImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class WallpaperTest {

    @Test fun aWidePictureKeepsItsMiddle() =
        assertEquals(Crop(4800, 2400, 1860, 0, 1080, 2400), cropFor(6000, 3000, 1080, 2400))

    @Test fun aTallPictureLosesTopAndBottomEqually() =
        assertEquals(Crop(1080, 3240, 0, 420, 1080, 2400), cropFor(2160, 6480, 1080, 2400))

    @Test fun aSmallPictureIsNotScaledUp() =
        assertEquals(Crop(800, 600, 265, 0, 270, 600), cropFor(800, 600, 1080, 2400))

    @Test fun aVeryThinPictureKeepsAPixel() {
        val crop = cropFor(10_000, 1, 1080, 2400)
        assertEquals(1, crop.cropWidth)
        assertEquals(1, crop.cropHeight)
    }

    private val body = ByteArray(1000) { it.toByte() }

    /** Answers each request with the next response. */
    private fun <T> serving(vararg responses: String, test: (url: String) -> T): T {
        ServerSocket(0, 10, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    responses.forEach { head ->
                        server.accept().use { socket ->
                            val input = socket.getInputStream().bufferedReader()
                            while (input.readLine().orEmpty().isNotEmpty()) Unit
                            val out = socket.getOutputStream()
                            out.write("HTTP/1.1 $head\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(body)
                            out.flush()
                        }
                    }
                }
            }
            return test("http://127.0.0.1:${server.localPort}/")
        }
    }

    private fun download(url: String, permissions: Permissions? = null, maxBytes: Long = 10_000): ByteArray {
        val file = File.createTempFile("wallpaper", null)
        try {
            runBlocking { downloadImage(url, permissions, file, maxBytes) }
            return file.readBytes()
        } finally {
            file.delete()
        }
    }

    @Test fun thePictureIsSavedAsItIs() = serving("200 OK") { assertArrayEquals(body, download(it)) }

    @Test fun anErrorPageIsNotAPicture() = serving("404 Not Found") { url ->
        val error = assertThrows(IllegalStateException::class.java) { download(url) }
        assertTrue(error.message!!.contains("404"))
    }

    @Test fun aLargeDownloadIsStopped() = serving("200 OK") { url ->
        assertThrows(IllegalArgumentException::class.java) { download(url, maxBytes = 999) }
        Unit
    }

    @Test fun aRedirectMustBeAllowedToo() =
        serving("302 Found\r\nLocation: http://elsewhere.invalid/", "200 OK") { url ->
            val permissions = Permissions(network = setOf("http://127.0.0.1"))
            val error = assertThrows(PermissionDeniedException::class.java) { download(url, permissions) }
            assertTrue(error.message!!.startsWith("display.setWallpaper()"))
        }
}
