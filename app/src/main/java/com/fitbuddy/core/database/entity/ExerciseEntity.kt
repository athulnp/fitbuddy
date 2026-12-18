package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup

/**
 * One row per catalogue exercise. Muscles, equipment and alternatives are
 * many-to-many and live in the join tables below; the ordered text lists belong to
 * the exercise alone and stay in columns.
 */
@Entity(tableName = "exercise")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    @ColumnInfo(name = "movement_pattern") val movementPattern: MovementPattern,
    val difficulty: Difficulty,
    val instructions: List<String>,
    @ColumnInfo(name = "common_mistakes") val commonMistakes: List<String>,
    @ColumnInfo(name = "safety_notes") val safetyNotes: List<String>,
    @ColumnInfo(defaultValue = "REPS") val measure: Measure = Measure.REPS,
)

enum class MuscleRole { PRIMARY, SECONDARY }

/** A muscle is either primary or secondary for an exercise, never both. */
@Entity(
    tableName = "exercise_muscle",
    primaryKeys = ["exercise_id", "muscle"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("muscle")],
)
data class ExerciseMuscleEntity(
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    val muscle: MuscleGroup,
    val role: MuscleRole,
)

@Entity(
    tableName = "exercise_equipment",
    primaryKeys = ["exercise_id", "equipment_id"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EquipmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["equipment_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("equipment_id")],
)
data class ExerciseEquipmentEntity(
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "equipment_id") val equipmentId: String,
)

/** [position] keeps the curated order, best substitute first. */
@Entity(
    tableName = "exercise_alternative",
    primaryKeys = ["exercise_id", "alternative_id"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["alternative_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("alternative_id")],
)
data class ExerciseAlternativeEntity(
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "alternative_id") val alternativeId: String,
    val position: Int,
)

data class ExerciseWithLinks(
    @Embedded val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "exercise_id")
    val muscles: List<ExerciseMuscleEntity>,
    @Relation(parentColumn = "id", entityColumn = "exercise_id")
    val equipment: List<ExerciseEquipmentEntity>,
    @Relation(parentColumn = "id", entityColumn = "exercise_id")
    val alternatives: List<ExerciseAlternativeEntity>,
)
