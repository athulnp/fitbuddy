package com.fitbuddy.data.mapper

import com.fitbuddy.core.database.entity.ExerciseEntity
import com.fitbuddy.domain.model.Exercise

fun ExerciseEntity.toDomain() = Exercise(
    id = id,
    name = name,
    description = description,
    primaryMuscles = primaryMuscles,
    secondaryMuscles = secondaryMuscles,
    movementPattern = movementPattern,
    difficulty = difficulty,
    equipmentIds = equipmentIds,
    instructions = instructions,
    commonMistakes = commonMistakes,
    safetyNotes = safetyNotes,
    alternativeIds = alternativeIds,
)
