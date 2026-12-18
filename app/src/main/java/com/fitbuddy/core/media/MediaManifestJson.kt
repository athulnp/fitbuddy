package com.fitbuddy.core.media

import com.fitbuddy.domain.media.MediaItem
import com.fitbuddy.domain.media.MediaManifest
import com.fitbuddy.domain.media.MediaRules
import com.fitbuddy.domain.media.MediaType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Shape of `manifest.json` at the media base URL:
 *
 * ```
 * { "version": 1, "exercises": [ { "exerciseId": "EX034", "media": [
 *     { "type": "ANIMATED_WEBP", "path": "exercises/squat.webp", "mimeType": "image/webp",
 *       "sizeBytes": 250000, "version": 1, "sha256": "…" } ] } ] }
 * ```
 *
 * The bundled vector illustration is always the fallback, so it is not listed.
 */
@Serializable
private data class ManifestDto(val version: Int, val exercises: List<ExerciseMediaDto> = emptyList())

@Serializable
private data class ExerciseMediaDto(val exerciseId: String, val media: List<MediaDto> = emptyList())

@Serializable
private data class MediaDto(
    val type: String,
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val version: Int,
    val sha256: String,
    val durationMillis: Long? = null,
)

object MediaManifestJson {
    private val json = Json { ignoreUnknownKeys = true }

    /** Unknown media types (from a newer manifest) and invalid entries are skipped, not fatal. */
    fun parse(text: String): MediaManifest {
        val dto = json.decodeFromString(ManifestDto.serializer(), text)
        val items = dto.exercises.flatMap { exercise ->
            exercise.media.mapNotNull { media ->
                val type = MediaType.entries.firstOrNull { it.name == media.type } ?: return@mapNotNull null
                MediaItem(
                    exerciseId = exercise.exerciseId,
                    type = type,
                    path = media.path,
                    mimeType = media.mimeType,
                    sizeBytes = media.sizeBytes,
                    version = media.version,
                    sha256 = media.sha256.lowercase(),
                    durationMillis = media.durationMillis,
                )
            }
        }
        return MediaRules.sanitize(MediaManifest(dto.version, items))
    }
}
