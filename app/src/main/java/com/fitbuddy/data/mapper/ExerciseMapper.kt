package com.fitbuddy.data.mapper

import com.fitbuddy.core.database.entity.ExerciseWithLinks
import com.fitbuddy.core.database.entity.MuscleRole
import com.fitbuddy.domain.model.Exercise

fun ExerciseWithLinks.toDomain() = Exercise(
    id = exercise.id,
    name = exercise.name,
    description = exercise.description,
    primaryMuscles = muscles.filter { it.role == MuscleRole.PRIMARY }.map { it.muscle }.toSet(),
    secondaryMuscles = muscles.filter { it.role == MuscleRole.SECONDARY }.map { it.muscle }.toSet(),
    movementPattern = exercise.movementPattern,
    difficulty = exercise.difficulty,
    equipmentIds = equipment.map { it.equipmentId }.toSet(),
    instructions = exercise.instructions,
    commonMistakes = exercise.commonMistakes,
    safetyNotes = exercise.safetyNotes,
    alternativeIds = alternatives.sortedBy { it.position }.map { it.alternativeId },
    measure = exercise.measure,
)
