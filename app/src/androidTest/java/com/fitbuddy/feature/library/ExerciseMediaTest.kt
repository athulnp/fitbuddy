package com.fitbuddy.feature.library

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.core.media.HttpMediaDownloader
import com.fitbuddy.core.media.HttpStatusException
import com.fitbuddy.core.media.ManifestState
import com.fitbuddy.core.media.TooLargeException
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.testing.TestAppState
import com.fitbuddy.testing.TestHttpServer
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseMediaTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val server = TestHttpServer()
    private val media get() = TestAppState.container.mediaManager

    /** A real (static) WebP made on the device; the platform decoder handles it like an animation file. */
    private val webp: ByteArray = ByteArrayOutputStream().also { out ->
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        bitmap.compress(format, 80, out)
    }.toByteArray()

    /** Not a playable MP4: checksum matches, but the player rejects it, which must fall back cleanly. */
    private val brokenVideo = ByteArray(2_000) { (it % 251).toByte() }

    // Every exercise ships with a clip, so the fallbacks are tested on two that have theirs taken away.
    private val demos get() = TestAppState.container.bundledDemos
    private val plain by lazy { exercise("EX063") }
    private val drawn by lazy { exercise("EX090") }

    private fun exercise(id: String): Exercise = runBlocking {
        TestAppState.container.exerciseRepository.observeExercises().first { it.isNotEmpty() }.first { it.id == id }
    }

    @Before
    fun setUp() {
        TestAppState.reset(onboardingCompleted = true)
        demos.overrides = emptyMap()
        val drawings = runBlocking { demos.demo(drawn.id) }!!.copy(clip = false, clipCredit = null)
        assertTrue("${drawn.id} has drawings", drawings.drawings > 0)
        demos.overrides = mapOf(plain.id to null, drawn.id to drawings)
        server.files["/manifest.json"] = """
            {"version": 1, "exercises": [{"exerciseId": "${plain.id}", "media": [
              {"type": "ANIMATED_WEBP", "path": "ex/demo.webp", "mimeType": "image/webp", "sizeBytes": ${webp.size}, "version": 1, "sha256": "${TestHttpServer.sha256(webp)}"},
              {"type": "VIDEO", "path": "ex/demo.mp4", "mimeType": "video/mp4", "sizeBytes": ${brokenVideo.size}, "version": 1, "sha256": "${TestHttpServer.sha256(brokenVideo)}"}
            ]}]}
        """.trimIndent().toByteArray()
        server.files["/ex/demo.webp"] = webp
        server.files["/ex/demo.mp4"] = brokenVideo
        TestAppState.container.mediaBaseUrlOverride = server.baseUrl
        runBlocking {
            media.clearAll()
            assertTrue(media.refreshManifest() is ManifestState.Loaded)
        }
    }

    @After
    fun tearDown() {
        demos.overrides = emptyMap()
        TestAppState.container.mediaBaseUrlOverride = null
        runBlocking { media.clearAll() }
        server.close()
    }

    private fun waitFor(matcher: SemanticsMatcher) = composeRule.waitUntil(timeoutMillis = 10_000) {
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openPlain() = open(plain.id, plain.name)

    private fun open(id: String, search: String) {
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
        composeRule.onNodeWithTag("nav_workouts").performClick()
        composeRule.onNodeWithTag("workouts_library").performClick()
        waitFor(hasTestTag("library_search"))
        composeRule.onNodeWithTag("filter_video").performClick() // Show exercises without a video too.
        composeRule.onNodeWithTag("library_search").performTextInput(search)
        // The results follow the typing, and the exercise may be further down the list than fits on the screen.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching { composeRule.onNodeWithTag("library_list").performScrollToNode(hasTestTag("exercise_$id")) }.isSuccess
        }
        composeRule.onNodeWithTag("exercise_$id").performClick()
        waitFor(hasTestTag("demo_card"))
    }

    @Test
    fun downloaderStreamsFilesAndReportsMissingAndOversizedOnes() = runBlocking {
        val downloader = HttpMediaDownloader()
        val out = ByteArrayOutputStream()
        downloader.download("${server.baseUrl}/ex/demo.webp", out, maxBytes = 1_000_000) {}
        assertEquals(webp.toList(), out.toByteArray().toList())
        try {
            downloader.download("${server.baseUrl}/missing.webp", ByteArrayOutputStream(), 1_000_000) {}
            fail("expected 404")
        } catch (expected: HttpStatusException) {
            assertEquals(404, expected.code)
        }
        try {
            downloader.download("${server.baseUrl}/ex/demo.mp4", ByteArrayOutputStream(), maxBytes = 100) {}
            fail("expected size limit")
        } catch (expected: TooLargeException) {
        }
    }

    @Test
    fun animationDownloadsOnRequestAndADamagedVideoFallsBack() {
        openPlain()
        // The built-in animation shows straight away; nothing is fetched until the user asks.
        // Wait out the screen transition and the animation file load before checking.
        composeRule.waitUntil(10_000) { runCatching { composeRule.onNodeWithTag("demo_bundled").assertIsDisplayed() }.isSuccess }
        assertEquals(listOf("/manifest.json"), server.requests.toList())

        composeRule.onNodeWithTag("demo_animation_download").performClick()
        waitFor(hasTestTag("demo_animation"))
        assertTrue("/ex/demo.webp" in server.requests)

        composeRule.onNodeWithTag("exercise_content").performScrollToNode(hasTestTag("demo_video"))
        composeRule.onNodeWithTag("demo_video").performClick()
        waitFor(hasTestTag("demo_video_error"))
        // The downloaded animation is still the demonstration shown. Scroll back to it: once it
        // is off screen the lazy list may no longer compose it.
        composeRule.onNodeWithTag("exercise_content").performScrollToNode(hasTestTag("demo_card"))
        waitFor(hasTestTag("demo_animation")) // It is decoded again after scrolling back.
        val usage = runBlocking { media.usage() }
        assertEquals("the damaged video is deleted", 0L, usage.videoBytes)
    }

    @Test
    fun offlineDownloadsFailWithoutLosingTheBuiltInAnimation() {
        server.close()
        openPlain()
        composeRule.onNodeWithTag("demo_animation_download").performClick()
        waitFor(hasTestTag("demo_animation_download_error"))
        composeRule.onNodeWithTag("demo_bundled").assertIsDisplayed()
        composeRule.onNodeWithTag("demo_animation_download_retry").assertIsDisplayed()
    }

    @Test
    fun withoutAMediaSourceTheBuiltInAnimationIsShown() {
        TestAppState.container.mediaBaseUrlOverride = null
        runBlocking { assertEquals(ManifestState.NotConfigured, media.refreshManifest()) }
        openPlain()
        // The exercise has a built-in animation, so there is no "not set up" note to show.
        composeRule.onNodeWithTag("demo_bundled").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("demo_not_configured")).fetchSemanticsNodes().size)
    }

    @Test
    fun aClipOfARealPersonPlaysWithItsCredit() {
        open("EX004", "barbell bench press")
        // Not just the player: a picture must have been drawn. An unplayable clip would fall back to drawings.
        waitFor(SemanticsMatcher.expectValue(ClipShowing, true))
        composeRule.onNodeWithTag("demo_credit").assertExists()
    }

    @Test
    fun drawingsShowWhenThereIsNoClip() {
        open(drawn.id, drawn.name)
        waitFor(hasTestTag("demo_drawing"))
        composeRule.onNodeWithTag("demo_credit").assertExists()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("demo_clip")).fetchSemanticsNodes().size)
    }

    @Test
    fun mediaSettingsShowUsageAndClearEverything() {
        runBlocking {
            val item = (media.manifest.value as ManifestState.Loaded).manifest.items.first()
            media.download(item)
        }
        composeRule.setContent { FitBuddyTheme { FitBuddyApp() } }
        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.onNodeWithTag("screen_profile").performScrollToNode(hasTestTag("profile_media"))
        composeRule.onNodeWithTag("profile_media").performClick()
        waitFor(hasTestTag("media_usage"))
        composeRule.onNodeWithTag("media_clear").performClick()
        composeRule.onNodeWithTag("media_clear_confirm").performClick()
        composeRule.waitUntil(10_000) { runBlocking { media.usage().imageBytes } == 0L }
    }
}
