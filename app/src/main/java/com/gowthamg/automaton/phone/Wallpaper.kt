package com.gowthamg.automaton.phone

import android.app.WallpaperManager
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.view.Display
import com.gowthamg.automaton.model.Permissions
import com.gowthamg.automaton.model.WallpaperScreen
import com.gowthamg.automaton.net.RequestInfo
import com.gowthamg.automaton.net.downloadImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Scale the picture to [width] by [height], then keep the given rectangle of that. */
internal data class Crop(
    val width: Int,
    val height: Int,
    val left: Int,
    val top: Int,
    val cropWidth: Int,
    val cropHeight: Int
)

/** The middle of a picture in the shape of the screen, scaled down to just cover it, never up. */
internal fun cropFor(width: Int, height: Int, screenWidth: Int, screenHeight: Int): Crop {
    val scale = min(1.0, max(screenWidth.toDouble() / width, screenHeight.toDouble() / height))
    val scaledWidth = max(1, (width * scale).roundToInt())
    val scaledHeight = max(1, (height * scale).roundToInt())
    val fit = min(scaledWidth.toDouble() / screenWidth, scaledHeight.toDouble() / screenHeight)
    val cropWidth = (screenWidth * fit).roundToInt().coerceIn(1, scaledWidth)
    val cropHeight = (screenHeight * fit).roundToInt().coerceIn(1, scaledHeight)
    return Crop(
        scaledWidth, scaledHeight,
        (scaledWidth - cropWidth) / 2, (scaledHeight - cropHeight) / 2,
        cropWidth, cropHeight
    )
}

/** Downloads the picture at [url] and makes it the wallpaper. Throws with the reason if it can't. */
internal suspend fun Context.setWallpaper(
    url: String, screen: WallpaperScreen, permissions: Permissions?, onAnswer: (RequestInfo) -> Unit = {}
) {
    val manager = WallpaperManager.getInstance(this)
    check(manager.isWallpaperSupported && manager.isSetWallpaperAllowed) {
        "This phone doesn't allow changing the wallpaper"
    }
    withContext(Dispatchers.IO) {
        val file = File.createTempFile("wallpaper", null, cacheDir)
        try {
            downloadImage(url, permissions, file, onAnswer = onAnswer)
            val bitmap = decodeForScreen(file)
            val flags = when (screen) {
                WallpaperScreen.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperScreen.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperScreen.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            try {
                check(manager.setBitmap(bitmap, null, true, flags) != 0) { "Android didn't set the wallpaper" }
            } finally {
                bitmap.recycle()
            }
        } finally {
            file.delete()
        }
    }
}

/** Cropped by Automaton, since Android would keep the left side of a wide picture. */
private fun Context.decodeForScreen(file: File) = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val mode = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).mode
        // Upright, however the phone is held right now
        val crop = cropFor(
            info.size.width, info.size.height,
            min(mode.physicalWidth, mode.physicalHeight), max(mode.physicalWidth, mode.physicalHeight)
        )
        decoder.setTargetSize(crop.width, crop.height)
        decoder.setCrop(Rect(crop.left, crop.top, crop.left + crop.cropWidth, crop.top + crop.cropHeight))
        // Hardware bitmaps can't be written to the wallpaper
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
} catch (e: IOException) {
    throw IllegalStateException("The link didn't give an image Android can read", e)
}
