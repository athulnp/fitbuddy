package com.fitbuddy.feature.library

import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plays the sample demonstration clip (480p H.264, muted MP4) end to end. The emulator's
 * own "goldfish" H.264 decoder fails on this system image, so the test selects the
 * platform software decoder that every Android device ships; real phones use their
 * hardware decoders through the app's default selection.
 */
@RunWith(AndroidJUnit4::class)
class VideoPlaybackTest {

    @Test
    fun theSampleClipDecodesAndRendersAFrame() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val clip = File(context.cacheDir, "sample_squat.mp4")
        instrumentation.context.assets.open("sample_squat.mp4").use { input -> clip.outputStream().use(input::copyTo) }

        val rendered = CountDownLatch(1)
        var error: PlaybackException? = null
        var player: ExoPlayer? = null
        val texture = SurfaceTexture(0)
        val surface = Surface(texture)
        val softwareFirst = MediaCodecSelector { mimeType, secure, tunneling ->
            MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling).filterNot { "goldfish" in it.name }
        }
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(context, DefaultRenderersFactory(context).setMediaCodecSelector(softwareFirst)).build().apply {
                setVideoSurface(surface)
                volume = 0f
                addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() = rendered.countDown()
                    override fun onPlayerError(e: PlaybackException) {
                        error = e
                        rendered.countDown()
                    }
                })
                setMediaItem(MediaItem.fromUri(Uri.fromFile(clip)))
                playWhenReady = true
                prepare()
            }
        }
        try {
            assertTrue("no frame within 10 s", rendered.await(10, TimeUnit.SECONDS))
            assertNull(error?.errorCodeName, error)
        } finally {
            instrumentation.runOnMainSync { player?.release() }
            surface.release()
            texture.release()
        }
    }
}
