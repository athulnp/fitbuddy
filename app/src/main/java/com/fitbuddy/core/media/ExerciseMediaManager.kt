package com.fitbuddy.core.media

import com.fitbuddy.domain.media.CachedFile
import com.fitbuddy.domain.media.MediaCachePolicy
import com.fitbuddy.domain.media.MediaItem
import com.fitbuddy.domain.media.MediaManifest
import com.fitbuddy.domain.media.MediaRules
import com.fitbuddy.domain.media.MediaType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class MediaFailure { NOT_CONFIGURED, NETWORK, NOT_FOUND, CORRUPT, TOO_LARGE }

sealed interface ManifestState {
    /** No media host in this build: bundled illustrations only. */
    data object NotConfigured : ManifestState
    data object NotLoaded : ManifestState
    data object Loading : ManifestState
    data class Loaded(val manifest: MediaManifest) : ManifestState
    data class Failed(val failure: MediaFailure) : ManifestState
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(val bytes: Long, val total: Long) : DownloadState {
        val fraction: Float get() = if (total <= 0) 0f else (bytes.toFloat() / total).coerceIn(0f, 1f)
    }
    data class Ready(val file: File) : DownloadState
    data class Failed(val failure: MediaFailure) : DownloadState
}

data class StoredMedia(val exerciseId: String, val type: MediaType, val file: File)

data class MediaUsage(val imageBytes: Long, val videoBytes: Long, val videos: List<StoredMedia>)

/**
 * Resolves, downloads, verifies and caches optional exercise media. Files live in the
 * app's directories, never in Room: animations in the cache directory (the system may
 * clear it), videos in files (they are the user's offline downloads). Each kind has
 * its own least-recently-used size limit. The network is used only from
 * [refreshManifest] and [download], which the UI calls after a user action.
 */
class ExerciseMediaManager(
    filesDir: File,
    cacheDir: File,
    private val baseUrl: () -> String?,
    private val downloader: MediaDownloader,
    private val clock: () -> Long = System::currentTimeMillis,
    private val imageCacheBytes: Long = MediaRules.DEFAULT_IMAGE_CACHE_BYTES,
    private val videoCacheBytes: Long = MediaRules.DEFAULT_VIDEO_CACHE_BYTES,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val manifestFile = File(filesDir, "media/manifest.json")
    private val imageDir = File(cacheDir, "media/images")
    private val videoDir = File(filesDir, "media/videos")

    private val manifestState = MutableStateFlow<ManifestState>(
        if (MediaRules.resolve(baseUrl(), MANIFEST) == null) ManifestState.NotConfigured else ManifestState.NotLoaded,
    )
    val manifest: StateFlow<ManifestState> = manifestState.asStateFlow()

    private val manifestMutex = Mutex()
    private val states = ConcurrentHashMap<String, MutableStateFlow<DownloadState>>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun dirFor(type: MediaType) = if (type == MediaType.VIDEO) videoDir else imageDir
    private fun limitFor(type: MediaType) = if (type == MediaType.VIDEO) videoCacheBytes else imageCacheBytes
    private fun fileFor(item: MediaItem) = File(dirFor(item.type), item.cacheFileName)
    private fun stateFlow(item: MediaItem) = states.getOrPut(item.cacheFileName) { MutableStateFlow(DownloadState.Idle) }

    fun downloadState(item: MediaItem): StateFlow<DownloadState> = stateFlow(item).asStateFlow()

    /** Reads the last downloaded manifest from disk. No network. */
    suspend fun loadCachedManifest(): ManifestState = manifestMutex.withLock {
        val current = manifestState.value
        // The base URL is read per call; pick up one that was configured after creation.
        if (current is ManifestState.NotConfigured && MediaRules.resolve(baseUrl(), MANIFEST) != null) {
            manifestState.value = ManifestState.NotLoaded
        } else if (current !is ManifestState.NotLoaded) {
            return current
        }
        withContext(io) {
            runCatching { MediaManifestJson.parse(manifestFile.readText()) }.getOrNull()
        }?.let { manifestState.value = ManifestState.Loaded(it) }
        manifestState.value
    }

    /** Downloads the manifest. On failure a previously loaded manifest stays in use. */
    suspend fun refreshManifest(): ManifestState = manifestMutex.withLock {
        val url = MediaRules.resolve(baseUrl(), MANIFEST) ?: return ManifestState.NotConfigured.also { manifestState.value = it }
        val previous = manifestState.value
        manifestState.value = ManifestState.Loading
        val result = try {
            val buffer = ByteArrayOutputStream()
            downloader.download(url, buffer, MAX_MANIFEST_BYTES) {}
            val text = buffer.toString(Charsets.UTF_8.name())
            val parsed = MediaManifestJson.parse(text)
            withContext(io) {
                manifestFile.parentFile?.ensureDirectory()
                manifestFile.writeText(text)
            }
            ManifestState.Loaded(parsed)
        } catch (cancelled: CancellationException) {
            manifestState.value = previous
            throw cancelled
        } catch (error: Exception) {
            if (previous is ManifestState.Loaded) previous else ManifestState.Failed(failureOf(error))
        }
        manifestState.value = result
        result
    }

    /** The cached file if present and complete; marks it as recently used. No network. */
    suspend fun cachedFile(item: MediaItem): File? = withContext(io) {
        val file = fileFor(item)
        if (file.isFile && file.length() == item.sizeBytes) {
            file.setLastModified(clock())
            stateFlow(item).value = DownloadState.Ready(file)
            file
        } else {
            null
        }
    }

    /**
     * Downloads, checks size and SHA-256, then moves the file into the cache, evicting
     * the least recently used files of the same kind if needed. A file that fails the
     * check is deleted. Calling it again while a download runs waits for that one.
     */
    suspend fun download(item: MediaItem): DownloadState {
        val state = stateFlow(item)
        val url = MediaRules.resolve(baseUrl(), item.path) ?: return DownloadState.Failed(MediaFailure.NOT_CONFIGURED).also { state.value = it }
        return locks.getOrPut(item.cacheFileName) { Mutex() }.withLock {
            cachedFile(item)?.let { return@withLock DownloadState.Ready(it) }
            val target = fileFor(item)
            val partial = File(target.parentFile, target.name + ".part")
            state.value = DownloadState.Downloading(0, item.sizeBytes)
            val result = try {
                val digest = MessageDigest.getInstance("SHA-256")
                withContext(io) {
                    target.parentFile?.ensureDirectory()
                    partial.outputStream().buffered().use { file ->
                        val hashing = object : java.io.OutputStream() {
                            override fun write(b: Int) = file.write(b).also { digest.update(b.toByte()) }
                            override fun write(b: ByteArray, off: Int, len: Int) = file.write(b, off, len).also { digest.update(b, off, len) }
                        }
                        downloader.download(url, hashing, item.sizeBytes) { bytes -> state.value = DownloadState.Downloading(bytes, item.sizeBytes) }
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                withContext(io) {
                    if (partial.length() != item.sizeBytes || hash != item.sha256) {
                        partial.delete()
                        DownloadState.Failed(MediaFailure.CORRUPT)
                    } else {
                        evictFor(item)
                        if (!partial.renameTo(target)) throw IOException("Could not store ${target.name}")
                        target.setLastModified(clock())
                        DownloadState.Ready(target)
                    }
                }
            } catch (cancelled: CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable + io) { partial.delete() }
                state.value = DownloadState.Idle
                throw cancelled
            } catch (error: Exception) {
                withContext(io) { partial.delete() }
                DownloadState.Failed(failureOf(error))
            }
            state.value = result
            result
        }
    }

    /** For a file that downloaded fine but will not decode: delete it so it is fetched again next time. */
    suspend fun markCorrupt(item: MediaItem) = withContext(io) {
        fileFor(item).delete()
        stateFlow(item).value = DownloadState.Failed(MediaFailure.CORRUPT)
    }

    suspend fun remove(item: MediaItem) = withContext(io) {
        fileFor(item).delete()
        stateFlow(item).value = DownloadState.Idle
    }

    suspend fun remove(stored: StoredMedia) = withContext(io) {
        stored.file.delete()
        states[stored.file.name]?.value = DownloadState.Idle
    }

    suspend fun usage(): MediaUsage = withContext(io) {
        MediaUsage(
            imageBytes = imageDir.mediaFiles().sumOf { it.length() },
            videoBytes = videoDir.mediaFiles().sumOf { it.length() },
            videos = videoDir.mediaFiles().sortedByDescending { it.lastModified() }.map {
                StoredMedia(it.name.substringBefore('_'), MediaType.VIDEO, it)
            },
        )
    }

    /** Deletes every downloaded file; the manifest is kept so media can be fetched again. */
    suspend fun clearAll() = withContext(io) {
        imageDir.deleteRecursively()
        videoDir.deleteRecursively()
        states.values.forEach { it.value = DownloadState.Idle }
    }

    private fun evictFor(item: MediaItem) {
        val dir = dirFor(item.type)
        val files = dir.mediaFiles().map { CachedFile(it.name, it.length(), it.lastModified()) }
        MediaCachePolicy.toEvict(files, limitFor(item.type), incomingBytes = item.sizeBytes, keep = setOf(item.cacheFileName))
            .forEach { name ->
                File(dir, name).delete()
                states[name]?.value = DownloadState.Idle
            }
    }

    private fun File.mediaFiles(): List<File> = listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()

    private fun failureOf(error: Exception): MediaFailure = when (error) {
        is HttpStatusException -> if (error.code == 404) MediaFailure.NOT_FOUND else MediaFailure.NETWORK
        is TooLargeException -> MediaFailure.TOO_LARGE
        is kotlinx.serialization.SerializationException, is IllegalArgumentException -> MediaFailure.CORRUPT
        else -> MediaFailure.NETWORK
    }

    private companion object {
        const val MANIFEST = "manifest.json"
        const val MAX_MANIFEST_BYTES = 512L * 1024
    }
}
