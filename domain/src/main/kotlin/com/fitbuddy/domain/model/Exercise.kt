package com.fitbuddy.domain.model

import com.fitbuddy.domain.catalog.EquipmentCatalog

/**
 * A catalogue exercise. IDs are stable (`EX001`) because they appear in plans,
 * history and backups; content can change between seed versions, IDs cannot.
 */
data class Exercise(
    val id: String,
    val name: String,
    val description: String,
    val primaryMuscles: Set<MuscleGroup>,
    val secondaryMuscles: Set<MuscleGroup>,
    val movementPattern: MovementPattern,
    val difficulty: Difficulty,
    /** Everything required; empty means bodyweight only. */
    val equipmentIds: Set<String>,
    val instructions: List<String>,
    val commonMistakes: List<String>,
    val safetyNotes: List<String>,
    val alternativeIds: List<String>,
    val measure: Measure = Measure.REPS,
) {
    val isBodyweight: Boolean get() = equipmentIds.isEmpty()

    fun canBeDoneAt(location: WorkoutLocation): Boolean =
        location.availableEquipmentIds.containsAll(equipmentIds)

    /** Equipment IDs for filtering, with bodyweight standing in for "nothing needed". */
    val equipmentOrBodyweight: Set<String>
        get() = equipmentIds.ifEmpty { setOf(EquipmentCatalog.BODYWEIGHT) }
}
