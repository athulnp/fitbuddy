package com.fitbuddy.domain.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaRulesTest {

    private val sha = "a".repeat(64)
    private fun item(
        exerciseId: String = "EX034",
        type: MediaType = MediaType.ANIMATED_WEBP,
        path: String = "exercises/squat.webp",
        mime: String = type.mimeType,
        size: Long = 250_000,
        version: Int = 1,
        checksum: String = sha,
    ) = MediaItem(exerciseId, type, path, mime, size, version, checksum)

    @Test
    fun `valid items pass and each kind of bad entry is reported`() {
        assertEquals(emptySet<ManifestProblem>(), MediaRules.problems(item()))
        assertEquals(setOf(ManifestProblem.PATH), MediaRules.problems(item(path = "../secret")))
        assertEquals(setOf(ManifestProblem.PATH), MediaRules.problems(item(path = "/abs/file.webp")))
        assertEquals(setOf(ManifestProblem.PATH), MediaRules.problems(item(path = "https://other.host/x.webp")))
        assertEquals(setOf(ManifestProblem.MIME_TYPE), MediaRules.problems(item(mime = "image/gif")))
        assertEquals(setOf(ManifestProblem.SIZE), MediaRules.problems(item(size = 0)))
        assertEquals(setOf(ManifestProblem.SIZE), MediaRules.problems(item(type = MediaType.VIDEO, path = "v.mp4", size = 50_000_000)))
        assertEquals(setOf(ManifestProblem.CHECKSUM), MediaRules.problems(item(checksum = "ABC")))
        assertEquals(setOf(ManifestProblem.VERSION), MediaRules.problems(item(version = 0)))
    }

    @Test
    fun `sanitising drops bad items and duplicates but keeps the rest`() {
        val manifest = MediaManifest(
            3,
            listOf(item(), item(path = "dup.webp"), item(exerciseId = "EX001", path = "../x"), item(type = MediaType.VIDEO, path = "squat.mp4")),
        )
        val clean = MediaRules.sanitize(manifest)
        assertEquals(listOf("exercises/squat.webp", "squat.mp4"), clean.items.map { it.path })
        assertEquals("squat.mp4", clean.item("EX034", MediaType.VIDEO)?.path)
        assertNull(clean.item("EX001", MediaType.ANIMATED_WEBP))
    }

    @Test
    fun `urls come from the configured base, never from a hard-coded host`() {
        assertEquals("https://cdn.test/media/exercises/squat.webp", MediaRules.resolve("https://cdn.test/media/", "exercises/squat.webp"))
        assertEquals("https://cdn.test/a.mp4", MediaRules.resolve(" https://cdn.test ", "/a.mp4"))
        assertNull(MediaRules.resolve("", "a.mp4"))
        assertNull(MediaRules.resolve(null, "a.mp4"))
        assertNull(MediaRules.resolve("ftp://cdn.test", "a.mp4"))
    }

    @Test
    fun `cache file names change with the media version`() {
        assertEquals("EX034_animated_webp_v2.webp", item(version = 2).cacheFileName)
        assertEquals("EX034_video_v1.mp4", item(type = MediaType.VIDEO).cacheFileName)
    }

    @Test
    fun `eviction removes least recently used files until the new file fits`() {
        val files = listOf(CachedFile("old", 40, 1), CachedFile("shown", 30, 2), CachedFile("recent", 30, 3))
        assertEquals(emptyList<String>(), MediaCachePolicy.toEvict(files, maxBytes = 100))
        assertEquals(listOf("old"), MediaCachePolicy.toEvict(files, maxBytes = 100, incomingBytes = 20))
        assertEquals(listOf("old", "recent"), MediaCachePolicy.toEvict(files, maxBytes = 100, incomingBytes = 70, keep = setOf("shown")))
    }

    @Test
    fun `video is never the automatic choice and animations need device support`() {
        assertEquals(DemoSource.ANIMATED_WEBP, MediaFallback.primary(animationCached = true, canPlayAnimation = true))
        assertEquals(DemoSource.VECTOR, MediaFallback.primary(animationCached = true, canPlayAnimation = false))
        assertEquals(DemoSource.VECTOR, MediaFallback.primary(animationCached = false, canPlayAnimation = true))
        assertEquals(DemoSource.BUNDLED_ANIMATION, MediaFallback.primary(animationCached = false, canPlayAnimation = true, hasBundledAnimation = true))
        assertEquals(DemoSource.ANIMATED_WEBP, MediaFallback.primary(animationCached = true, canPlayAnimation = true, hasBundledAnimation = true))
        assertEquals(DemoSource.BUNDLED_ANIMATION, MediaFallback.primary(animationCached = true, canPlayAnimation = false, hasBundledAnimation = true))
        assertTrue(DemoSource.entries.none { it.name == "VIDEO" })
    }

    @Test
    fun `the most realistic bundled demonstration wins`() {
        fun primary(clip: Boolean, drawing: Boolean, cached: Boolean = false) =
            MediaFallback.primary(cached, canPlayAnimation = true, hasBundledAnimation = true, hasBundledClip = clip, hasBundledDrawing = drawing)
        assertEquals(DemoSource.BUNDLED_CLIP, primary(clip = true, drawing = true))
        assertEquals(DemoSource.BUNDLED_DRAWING, primary(clip = false, drawing = true))
        assertEquals(DemoSource.BUNDLED_ANIMATION, primary(clip = false, drawing = false))
        assertEquals(DemoSource.ANIMATED_WEBP, primary(clip = true, drawing = true, cached = true))
    }
}
