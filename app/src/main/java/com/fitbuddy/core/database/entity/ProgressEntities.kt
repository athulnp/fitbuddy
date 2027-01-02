package com.fitbuddy.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.RecordType

/** Written when a workout is finished; the exercise name is a snapshot, like the rest of history. */
@Entity(
    tableName = "personal_record",
    foreignKeys = [
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exercise_id"]),
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exercise_id", "type"), Index("session_id"), Index("achieved_at")],
)
data class PersonalRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "exercise_name") val exerciseName: String,
    val type: RecordType,
    val value: Double,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "achieved_at") val achievedAt: Long,
)

/** Body weight in kg, body fat in percent, circumferences in cm. */
@Entity(tableName = "progress_measurement", indices = [Index("type", "measured_at")])
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: MeasurementType,
    val value: Double,
    @ColumnInfo(name = "measured_at") val measuredAt: Long,
)

/** Aggregate row for history lists, computed in SQL. */
data class SessionStatsRow(
    val id: Long,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long?,
    @ColumnInfo(name = "paused_millis") val pausedMillis: Long,
    @ColumnInfo(name = "plan_name") val planName: String?,
    @ColumnInfo(name = "day_name") val dayName: String?,
    @ColumnInfo(name = "completed_sets") val completedSets: Int,
    val exercises: Int,
    val volume: Double,
)

/** Completed sets of one exercise in one workout, counted in SQL. */
data class TrainedExerciseRow(
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    val sets: Int,
)

/** One completed set with its workout, for exercise history. */
data class HistorySetRow(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "exercise_name") val exerciseName: String,
    val measure: Measure,
    @ColumnInfo(name = "actual_reps") val actualReps: Int?,
    @ColumnInfo(name = "actual_weight_kg") val actualWeightKg: Double?,
)
