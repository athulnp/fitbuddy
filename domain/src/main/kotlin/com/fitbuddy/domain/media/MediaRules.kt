package com.fitbuddy.domain.media

enum class MediaType(val mimeType: String, val extension: String) {
    ANIMATED_WEBP("image/webp", "webp"),
    VIDEO("video/mp4", "mp4"),
}

/**
 * One downloadable demonstration. [path] is relative to the configured media base
 * URL, so the hosting provider can change without touching the manifest or the app.
 */
data class MediaItem(
    val exerciseId: String,
    val type: MediaType,
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val version: Int,
    val sha256: String,
    val durationMillis: Long? = null,
) {
    /** Stable cache file name; a new version is a new file, so stale media is never shown. */
    val cacheFileName: String get() = "${exerciseId}_${type.name.lowercase()}_v$version.${type.extension}"
}

data class MediaManifest(val version: Int, val items: List<MediaItem>) {
    fun itemsFor(exerciseId: String): List<MediaItem> = items.filter { it.exerciseId == exerciseId }
    fun item(exerciseId: String, type: MediaType): MediaItem? = items.firstOrNull { it.exerciseId == exerciseId && it.type == type }
}

enum class ManifestProblem { PATH, MIME_TYPE, SIZE, CHECKSUM, VERSION, DUPLICATE }

object MediaRules {
    /** Spec targets: animations a few hundred KB, videos about 0.5–1 MB. The caps leave headroom, nothing more. */
    // Decimal megabytes, the same unit the app shows to people.
    const val MAX_WEBP_BYTES = 3_000_000L
    const val MAX_VIDEO_BYTES = 8_000_000L

    const val DEFAULT_IMAGE_CACHE_BYTES = 50_000_000L
    const val DEFAULT_VIDEO_CACHE_BYTES = 100_000_000L

    private val SHA256 = Regex("[0-9a-f]{64}")
    private val SAFE_PATH = Regex("[A-Za-z0-9._/-]+")

    fun maxBytes(type: MediaType) = if (type == MediaType.VIDEO) MAX_VIDEO_BYTES else MAX_WEBP_BYTES

    /** Problems per item; items with problems are dropped rather than failing the whole manifest. */
    fun problems(item: MediaItem): Set<ManifestProblem> = buildSet {
        if (!SAFE_PATH.matches(item.path) || item.path.startsWith("/") || item.path.split('/').any { it == ".." || it.isEmpty() }) {
            add(ManifestProblem.PATH)
        }
        if (item.mimeType != item.type.mimeType) add(ManifestProblem.MIME_TYPE)
        if (item.sizeBytes <= 0 || item.sizeBytes > maxBytes(item.type)) add(ManifestProblem.SIZE)
        if (!SHA256.matches(item.sha256)) add(ManifestProblem.CHECKSUM)
        if (item.version < 1) add(ManifestProblem.VERSION)
    }

    /** Keeps valid items, and only the first entry per exercise and media type. */
    fun sanitize(manifest: MediaManifest): MediaManifest {
        val seen = mutableSetOf<Pair<String, MediaType>>()
        return manifest.copy(items = manifest.items.filter { problems(it).isEmpty() && seen.add(it.exerciseId to it.type) })
    }

    /** Joins the configured base URL and a manifest path; null when no media host is configured. */
    fun resolve(baseUrl: String?, path: String): String? {
        val base = baseUrl?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return null
        return base.trimEnd('/') + "/" + path.trimStart('/')
    }
}

data class CachedFile(val name: String, val sizeBytes: Long, val lastUsedMillis: Long)

object MediaCachePolicy {
    /**
     * Least-recently-used files to delete so the cache fits in [maxBytes] after adding
     * [incomingBytes]. Files in [keep] (for example the one being shown) are never chosen.
     */
    fun toEvict(files: List<CachedFile>, maxBytes: Long, incomingBytes: Long = 0, keep: Set<String> = emptySet()): List<String> {
        var total = files.sumOf { it.sizeBytes } + incomingBytes
        val evicted = mutableListOf<String>()
        for (file in files.sortedBy { it.lastUsedMillis }) {
            if (total <= maxBytes) break
            if (file.name in keep) continue
            evicted += file.name
            total -= file.sizeBytes
        }
        return evicted
    }
}

/** What the exercise screen shows before the user asks for anything. */
enum class DemoSource { ANIMATED_WEBP, BUNDLED_CLIP, BUNDLED_DRAWING, BUNDLED_ANIMATION, VECTOR }

object MediaFallback {
    /**
     * Spec hierarchy: a downloaded animation if the device can play it, then what ships with
     * the app, most realistic first: a clip of a person, anatomical drawings, the animated
     * figure, the still vector. Downloaded video is never chosen automatically; it plays
     * only after the user taps it.
     */
    fun primary(
        animationCached: Boolean,
        canPlayAnimation: Boolean,
        hasBundledAnimation: Boolean = false,
        hasBundledClip: Boolean = false,
        hasBundledDrawing: Boolean = false,
    ): DemoSource = when {
        animationCached && canPlayAnimation -> DemoSource.ANIMATED_WEBP
        hasBundledClip -> DemoSource.BUNDLED_CLIP
        hasBundledDrawing -> DemoSource.BUNDLED_DRAWING
        hasBundledAnimation -> DemoSource.BUNDLED_ANIMATION
        else -> DemoSource.VECTOR
    }
}
