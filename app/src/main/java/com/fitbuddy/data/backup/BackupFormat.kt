package com.fitbuddy.data.backup

import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.RecordType
import kotlinx.serialization.Serializable

/**
 * Full backup file, version [BackupFile.CURRENT_VERSION]. Weights are kg, times are epoch
 * millis. `id` fields are only references inside the file (plan days from the schedule,
 * workouts from records); restoring assigns new database ids.
 *
 * Only finished workouts are included: a workout in progress belongs to this phone, and
 * cancelled workouts are not part of history. The app has no custom exercises yet, so
 * exercises are referenced by their catalogue id.
 *
 * A new field with a default keeps the version; removing or changing the meaning of a
 * field needs a new version and a converter for older files.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val formatVersion: Int = CURRENT_VERSION,
    val appVersion: String = "",
    val exportedAt: Long = 0,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val profile: BackupProfile? = null,
    val locations: List<BackupLocation> = emptyList(),
    val plans: List<BackupPlan> = emptyList(),
    val schedule: List<BackupScheduleEntry> = emptyList(),
    val workouts: List<BackupWorkout> = emptyList(),
    val personalRecords: List<BackupRecord> = emptyList(),
    val measurements: List<BackupMeasurement> = emptyList(),
) {
    companion object {
        const val FORMAT = "fitbuddy-backup"
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class BackupProfile(
    val displayName: String? = null,
    val birthYear: Int? = null,
    val heightCm: Int? = null,
    val experience: ExperienceLevel? = null,
    val goals: List<FitnessGoal> = emptyList(),
    val daysPerWeek: Int? = null,
    val sessionMinutes: Int? = null,
    val avoidedMovements: List<MovementPattern> = emptyList(),
    val preferredMuscles: List<MuscleGroup> = emptyList(),
    val limitationsNote: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Serializable
data class BackupLocation(
    val id: Long,
    val type: LocationType,
    val name: String,
    val createdAt: Long = 0,
    val equipmentIds: List<String> = emptyList(),
)

@Serializable
data class BackupPlan(
    val id: Long,
    val name: String,
    val splitType: SplitType,
    val locationId: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val days: List<BackupDay> = emptyList(),
)

@Serializable
data class BackupDay(
    val id: Long,
    val name: String,
    val exercises: List<BackupPlannedExercise> = emptyList(),
)

@Serializable
data class BackupPlannedExercise(
    val exerciseId: String,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val targetWeightKg: Double? = null,
    val restSeconds: Int,
    val measure: Measure = Measure.REPS,
)

/** [dayOfWeek] is ISO (1 = Monday); [dayId] is a [BackupDay.id]. */
@Serializable
data class BackupScheduleEntry(val dayOfWeek: Int, val dayId: Long)

@Serializable
data class BackupWorkout(
    val id: Long,
    val planName: String? = null,
    val dayName: String? = null,
    val sourceDayId: Long? = null,
    val locationId: Long? = null,
    val startedAt: Long,
    val endedAt: Long,
    val pausedMillis: Long = 0,
    val notes: String = "",
    val exercises: List<BackupWorkoutExercise> = emptyList(),
)

@Serializable
data class BackupWorkoutExercise(
    val plannedExerciseId: String? = null,
    val exerciseId: String,
    val exerciseName: String,
    val measure: Measure = Measure.REPS,
    val targetSets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val targetWeightKg: Double? = null,
    val restSeconds: Int,
    val skipped: Boolean = false,
    val sets: List<BackupSet> = emptyList(),
)

@Serializable
data class BackupSet(
    val setNumber: Int,
    val status: SetStatus,
    val actualReps: Int? = null,
    val actualWeightKg: Double? = null,
    val rpe: Int? = null,
    val completedAt: Long? = null,
)

/** [workoutId] is a [BackupWorkout.id]. */
@Serializable
data class BackupRecord(
    val exerciseId: String,
    val exerciseName: String,
    val type: RecordType,
    val value: Double,
    val workoutId: Long,
    val achievedAt: Long,
)

@Serializable
data class BackupMeasurement(val type: MeasurementType, val value: Double, val measuredAt: Long)

/**
 * A workout plan shared with a friend. Holds only the plan itself: no target weights,
 * location, schedule, history or profile.
 */
@Serializable
data class SharedWorkout(
    val format: String = FORMAT,
    val formatVersion: Int = CURRENT_VERSION,
    val name: String,
    val splitType: SplitType,
    val days: List<SharedDay>,
) {
    companion object {
        const val FORMAT = "fitbuddy-workout"
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class SharedDay(val name: String, val exercises: List<SharedExercise>)

/** [exerciseName] is informational, for people reading the file; import uses [exerciseId]. */
@Serializable
data class SharedExercise(
    val exerciseId: String,
    val exerciseName: String = "",
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val restSeconds: Int,
    val measure: Measure = Measure.REPS,
)
