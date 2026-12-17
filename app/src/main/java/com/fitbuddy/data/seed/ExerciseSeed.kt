package com.fitbuddy.data.seed

import com.fitbuddy.core.database.entity.ExerciseEntity
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Shape of `assets/exercises.json`. Unknown enum names fail parsing, which the seed test catches. */
@Serializable
data class ExerciseSeedFile(
    val version: Int,
    val exercises: List<ExerciseSeedItem>,
)

@Serializable
data class ExerciseSeedItem(
    val id: String,
    val name: String,
    val description: String,
    val primaryMuscles: Set<MuscleGroup>,
    val secondaryMuscles: Set<MuscleGroup> = emptySet(),
    val movementPattern: MovementPattern,
    val difficulty: Difficulty,
    val equipment: Set<String> = emptySet(),
    val instructions: List<String>,
    val commonMistakes: List<String> = emptyList(),
    val safetyNotes: List<String> = emptyList(),
    val alternatives: List<String> = emptyList(),
)

object ExerciseSeed {
    const val ASSET = "exercises.json"

    /**
     * Must match `version` in the asset (a unit test checks). Kept in code so an
     * already-seeded database is recognised without reading the file.
     */
    const val VERSION = 1

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): ExerciseSeedFile = json.decodeFromString(ExerciseSeedFile.serializer(), text)
}

fun ExerciseSeedItem.toEntity() = ExerciseEntity(
    id = id,
    name = name,
    description = description,
    primaryMuscles = primaryMuscles,
    secondaryMuscles = secondaryMuscles,
    movementPattern = movementPattern,
    difficulty = difficulty,
    equipmentIds = equipment,
    instructions = instructions,
    commonMistakes = commonMistakes,
    safetyNotes = safetyNotes,
    alternativeIds = alternatives,
)
