package com.fitbuddy.core.media

import com.fitbuddy.domain.media.MediaItem
import com.fitbuddy.domain.media.MediaType
import java.io.IOException
import java.io.OutputStream
import java.net.UnknownHostException
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseMediaManagerTest {

    /** Serves byte arrays by URL; anything else is a network failure. */
    private class FakeDownloader : MediaDownloader {
        val files = mutableMapOf<String, ByteArray>()
        val requested = mutableListOf<String>()
        override suspend fun download(url: String, output: OutputStream, maxBytes: Long, onProgress: (Long) -> Unit) {
            requested += url
            val bytes = files[url] ?: throw UnknownHostException(url)
            if (bytes.size > maxBytes) throw TooLargeException()
            output.write(bytes)
            onProgress(bytes.size.toLong())
        }
    }

    private val root = Files.createTempDirectory("media").toFile()
    private val downloader = FakeDownloader()
    private var now = 1_000L
    private var base: String? = "https://cdn.test/media"

    private fun manager(imageLimit: Long = 1_000) = ExerciseMediaManager(
        filesDir = root.resolve("files"),
        cacheDir = root.resolve("cache"),
        baseUrl = { base },
        downloader = downloader,
        clock = { now },
        imageCacheBytes = imageLimit,
    )

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun webp(exerciseId: String, bytes: ByteArray, checksum: String = sha(bytes)) =
        MediaItem(exerciseId, MediaType.ANIMATED_WEBP, "ex/$exerciseId.webp", "image/webp", bytes.size.toLong(), 1, checksum)

    private fun serve(item: MediaItem, bytes: ByteArray) {
        downloader.files["https://cdn.test/media/${item.path}"] = bytes
    }

    @Test
    fun `without a configured host nothing touches the network`() = runTest {
        base = ""
        val media = manager()
        assertEquals(ManifestState.NotConfigured, media.manifest.value)
        assertEquals(ManifestState.NotConfigured, media.refreshManifest())
        assertEquals(DownloadState.Failed(MediaFailure.NOT_CONFIGURED), media.download(webp("EX001", ByteArray(10))))
        assertTrue(downloader.requested.isEmpty())
    }

    @Test
    fun `manifest is fetched, saved, and read back offline by a new instance`() = runTest {
        val sum = "b".repeat(64)
        downloader.files["https://cdn.test/media/manifest.json"] = """
            {"version": 4, "exercises": [{"exerciseId": "EX034", "media": [
              {"type": "ANIMATED_WEBP", "path": "ex/squat.webp", "mimeType": "image/webp", "sizeBytes": 10, "version": 1, "sha256": "$sum"},
              {"type": "HOLOGRAM", "path": "ex/squat.holo", "mimeType": "x/y", "sizeBytes": 10, "version": 1, "sha256": "$sum"},
              {"type": "VIDEO", "path": "../escape.mp4", "mimeType": "video/mp4", "sizeBytes": 10, "version": 1, "sha256": "$sum"}
            ]}]}
        """.trimIndent().toByteArray()

        val loaded = manager().refreshManifest() as ManifestState.Loaded
        assertEquals(4, loaded.manifest.version)
        assertEquals(listOf(MediaType.ANIMATED_WEBP), loaded.manifest.items.map { it.type })

        downloader.files.clear()
        val offline = manager()
        assertEquals(ManifestState.NotLoaded, offline.manifest.value)
        assertTrue(offline.loadCachedManifest() is ManifestState.Loaded)
        // A failed refresh keeps the manifest that already works.
        assertTrue(offline.refreshManifest() is ManifestState.Loaded)
        assertEquals(ManifestState.Failed(MediaFailure.NETWORK), manager().refreshManifest())
    }

    @Test
    fun `a verified download is cached and reused without the network`() = runTest {
        val bytes = ByteArray(300) { it.toByte() }
        val item = webp("EX034", bytes)
        serve(item, bytes)
        val media = manager()

        val ready = media.download(item) as DownloadState.Ready
        assertEquals(bytes.toList(), ready.file.readBytes().toList())
        assertEquals(ready, media.downloadState(item).value)

        downloader.files.clear()
        assertEquals(ready.file, manager().cachedFile(item))
        assertEquals(1, downloader.requested.size)
    }

    @Test
    fun `a checksum mismatch deletes the file and reports corruption`() = runTest {
        val bytes = ByteArray(100) { 7 }
        val item = webp("EX034", bytes, checksum = "c".repeat(64))
        serve(item, bytes)
        val media = manager()
        assertEquals(DownloadState.Failed(MediaFailure.CORRUPT), media.download(item))
        assertNull(media.cachedFile(item))
        assertTrue(root.walk().none { it.isFile && it.name.startsWith("EX034") })
    }

    @Test
    fun `offline, missing and oversized files fail cleanly`() = runTest {
        val media = manager()
        assertEquals(DownloadState.Failed(MediaFailure.NETWORK), media.download(webp("EX001", ByteArray(10))))

        val oversized = webp("EX002", ByteArray(10))
        serve(oversized, ByteArray(50))
        assertEquals(DownloadState.Failed(MediaFailure.TOO_LARGE), media.download(oversized))

        val notFound = object : MediaDownloader {
            override suspend fun download(url: String, output: OutputStream, maxBytes: Long, onProgress: (Long) -> Unit) = throw HttpStatusException(404)
        }
        val missing = ExerciseMediaManager(root.resolve("f2"), root.resolve("c2"), { base }, notFound)
        assertEquals(DownloadState.Failed(MediaFailure.NOT_FOUND), missing.download(webp("EX003", ByteArray(10))))
        assertEquals(DownloadState.Failed(MediaFailure.NETWORK), ExerciseMediaManager(root.resolve("f3"), root.resolve("c3"), { base }, object : MediaDownloader {
            override suspend fun download(url: String, output: OutputStream, maxBytes: Long, onProgress: (Long) -> Unit) = throw IOException("reset")
        }).download(webp("EX004", ByteArray(10))))
    }

    @Test
    fun `the image cache stays within its limit by dropping the least recently used`() = runTest {
        val media = manager(imageLimit = 1_000)
        val items = listOf("EX001", "EX002", "EX003").map { id -> ByteArray(400) { id.last().code.toByte() }.let { webp(id, it).also { item -> serve(item, it) } } }
        items.forEach { item ->
            now += 1_000
            media.download(item)
        }
        assertNull(media.cachedFile(items[0]))
        assertEquals(DownloadState.Idle, media.downloadState(items[0]).value)
        assertTrue(media.cachedFile(items[1]) != null && media.cachedFile(items[2]) != null)
        assertEquals(800L, media.usage().imageBytes)
    }

    @Test
    fun `videos can be listed, removed one by one, and everything cleared`() = runTest {
        val bytes = ByteArray(200) { 1 }
        val video = MediaItem("EX036", MediaType.VIDEO, "ex/squat.mp4", "video/mp4", 200, 1, sha(bytes))
        val image = webp("EX034", ByteArray(50) { 2 }).also { serve(it, ByteArray(50) { 2 }) }
        serve(video, bytes)
        val media = manager()
        media.download(video)
        media.download(image)

        val usage = media.usage()
        assertEquals(listOf("EX036"), usage.videos.map { it.exerciseId })
        assertEquals(200L, usage.videoBytes)
        media.remove(usage.videos.single())
        assertEquals(0L, media.usage().videoBytes)
        assertEquals(DownloadState.Idle, media.downloadState(video).value)

        media.clearAll()
        assertEquals(0L, media.usage().imageBytes)
        assertFalse(media.cachedFile(image) != null)
    }
}
