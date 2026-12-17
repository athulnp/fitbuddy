package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup

/**
 * One row per catalogue exercise. Muscles, equipment and text lists are stored in
 * columns rather than join tables: the catalogue is small and always loaded whole,
 * and the seed test checks every equipment and alternative ID resolves.
 */
@Entity(tableName = "exercise")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    @ColumnInfo(name = "primary_muscles") val primaryMuscles: Set<MuscleGroup>,
    @ColumnInfo(name = "secondary_muscles") val secondaryMuscles: Set<MuscleGroup>,
    @ColumnInfo(name = "movement_pattern") val movementPattern: MovementPattern,
    val difficulty: Difficulty,
    @ColumnInfo(name = "equipment_ids") val equipmentIds: Set<String>,
    val instructions: List<String>,
    @ColumnInfo(name = "common_mistakes") val commonMistakes: List<String>,
    @ColumnInfo(name = "safety_notes") val safetyNotes: List<String>,
    @ColumnInfo(name = "alternative_ids") val alternativeIds: List<String>,
)
