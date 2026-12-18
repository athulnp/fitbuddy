package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SetStatus

/**
 * A performed workout. Plan and day names are snapshots; the links back to the
 * day and location are SET NULL so deleting a plan never touches history.
 */
@Entity(
    tableName = "workout_session",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutDayEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_day_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = WorkoutLocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["location_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("source_day_id"), Index("location_id"), Index("state"), Index("started_at")],
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val state: SessionState,
    @ColumnInfo(name = "plan_name") val planName: String?,
    @ColumnInfo(name = "day_name") val dayName: String?,
    @ColumnInfo(name = "source_day_id") val sourceDayId: Long?,
    @ColumnInfo(name = "location_id") val locationId: Long?,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long?,
    @ColumnInfo(name = "paused_at") val pausedAt: Long?,
    @ColumnInfo(name = "paused_millis") val pausedMillis: Long,
    @ColumnInfo(name = "rest_ends_at") val restEndsAt: Long?,
    @ColumnInfo(name = "rest_total_seconds") val restTotalSeconds: Int?,
    val notes: String,
)

/** Name, measure and targets are copied from the plan when the workout starts. */
@Entity(
    tableName = "workout_session_exercise",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exercise_id"]),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["planned_exercise_id"]),
    ],
    indices = [Index("session_id"), Index("exercise_id"), Index("planned_exercise_id")],
)
data class WorkoutSessionExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val position: Int,
    @ColumnInfo(name = "planned_exercise_id") val plannedExerciseId: String?,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "exercise_name") val exerciseName: String,
    val measure: Measure,
    @ColumnInfo(name = "target_sets") val targetSets: Int,
    @ColumnInfo(name = "reps_min") val repsMin: Int,
    @ColumnInfo(name = "reps_max") val repsMax: Int,
    @ColumnInfo(name = "target_weight_kg") val targetWeightKg: Double?,
    @ColumnInfo(name = "rest_seconds") val restSeconds: Int,
    val skipped: Boolean,
)

/** `actual_reps` holds seconds for timed exercises; weight is in kg. */
@Entity(
    tableName = "workout_set",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("session_exercise_id"), Index("completed_at")],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_exercise_id") val sessionExerciseId: Long,
    @ColumnInfo(name = "set_number") val setNumber: Int,
    val status: SetStatus,
    @ColumnInfo(name = "actual_reps") val actualReps: Int?,
    @ColumnInfo(name = "actual_weight_kg") val actualWeightKg: Double?,
    val rpe: Int?,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
)
