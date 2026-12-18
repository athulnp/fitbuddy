package com.fitbuddy.data.seed

import com.fitbuddy.core.database.entity.ExerciseAlternativeEntity
import com.fitbuddy.core.database.entity.ExerciseEntity
import com.fitbuddy.core.database.entity.ExerciseEquipmentEntity
import com.fitbuddy.core.database.entity.ExerciseMuscleEntity
import com.fitbuddy.core.database.entity.MuscleRole
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Measure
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
    val measure: Measure = Measure.REPS,
)

object ExerciseSeed {
    const val ASSET = "exercises.json"

    /**
     * Must match `version` in the asset (a unit test checks). Kept in code so an
     * already-seeded database is recognised without reading the file.
     */
    const val VERSION = 3

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): ExerciseSeedFile = json.decodeFromString(ExerciseSeedFile.serializer(), text)
}

fun ExerciseSeedItem.toEntity() = ExerciseEntity(
    id = id,
    name = name,
    description = description,
    movementPattern = movementPattern,
    difficulty = difficulty,
    instructions = instructions,
    commonMistakes = commonMistakes,
    safetyNotes = safetyNotes,
    measure = measure,
)

fun ExerciseSeedItem.muscleLinks(): List<ExerciseMuscleEntity> =
    primaryMuscles.map { ExerciseMuscleEntity(id, it, MuscleRole.PRIMARY) } +
        secondaryMuscles.map { ExerciseMuscleEntity(id, it, MuscleRole.SECONDARY) }

fun ExerciseSeedItem.equipmentLinks(): List<ExerciseEquipmentEntity> =
    equipment.map { ExerciseEquipmentEntity(id, it) }

fun ExerciseSeedItem.alternativeLinks(): List<ExerciseAlternativeEntity> =
    alternatives.mapIndexed { index, alternativeId -> ExerciseAlternativeEntity(id, alternativeId, position = index) }
