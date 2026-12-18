package com.fitbuddy.core.media

import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.os.Build
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decoding boundary for animated demonstrations, so the UI never depends on the decoder. */
interface AnimatedImageLoader {
    /** False where the platform cannot play Animated WebP; the bundled illustration is shown instead. */
    val isSupported: Boolean

    /** Decodes off the main thread; null when the file cannot be decoded. */
    suspend fun load(file: File): Drawable?
}

/**
 * Native `ImageDecoder` (Android 9+), which yields an `AnimatedImageDrawable` for
 * Animated WebP. Frames are capped at [maxDimension] pixels to bound memory use.
 */
class PlatformAnimatedImageLoader(private val maxDimension: Int = 720) : AnimatedImageLoader {

    override val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    override suspend fun load(file: File): Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return withContext(Dispatchers.IO) {
            try {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    val largest = maxOf(info.size.width, info.size.height)
                    if (largest > maxDimension) {
                        val scale = maxDimension.toFloat() / largest
                        decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                    }
                }
            } catch (error: java.io.IOException) {
                null
            } catch (error: IllegalArgumentException) {
                null
            }
        }
    }
}
