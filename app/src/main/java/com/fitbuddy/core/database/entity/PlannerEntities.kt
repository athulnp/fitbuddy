package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SplitType

@Entity(
    tableName = "workout_plan",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutLocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("location_id")],
)
data class WorkoutPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "split_type") val splitType: SplitType,
    @ColumnInfo(name = "location_id") val locationId: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "workout_day",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["plan_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("plan_id")],
)
data class WorkoutDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "plan_id") val planId: Long,
    val name: String,
    val position: Int,
)

/** Exercises are never deleted from the catalogue, so the exercise reference cannot dangle. */
@Entity(
    tableName = "workout_exercise",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["day_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
        ),
    ],
    indices = [Index("day_id"), Index("exercise_id")],
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "day_id") val dayId: Long,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    val position: Int,
    val sets: Int,
    @ColumnInfo(name = "reps_min") val repsMin: Int,
    @ColumnInfo(name = "reps_max") val repsMax: Int,
    @ColumnInfo(name = "target_weight_kg") val targetWeightKg: Double?,
    @ColumnInfo(name = "rest_seconds") val restSeconds: Int,
    /** Plans saved before version 5 count reps. */
    @ColumnInfo(defaultValue = "REPS") val measure: Measure = Measure.REPS,
)

/** One workout per weekday at most; `day_of_week` is ISO (1 = Monday). */
@Entity(
    tableName = "workout_schedule",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["workout_day_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("workout_day_id")],
)
data class WorkoutScheduleEntity(
    @PrimaryKey @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
    @ColumnInfo(name = "workout_day_id") val workoutDayId: Long,
)
