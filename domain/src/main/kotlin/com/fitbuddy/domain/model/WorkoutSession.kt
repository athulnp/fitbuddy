package com.fitbuddy.domain.model

/** No session row means "not started"; [IN_PROGRESS] and [PAUSED] are the active states. */
enum class SessionState {
    IN_PROGRESS, PAUSED, COMPLETED, CANCELLED;

    val isActive: Boolean get() = this == IN_PROGRESS || this == PAUSED
}

enum class SetStatus { PLANNED, COMPLETED }

/**
 * A performed workout. Names and targets are copied in when it starts, so editing
 * or deleting the plan afterwards never changes history. Times are epoch millis.
 */
data class WorkoutSession(
    val id: Long,
    val state: SessionState,
    /** Null for a quick-start workout. */
    val planName: String?,
    val dayName: String?,
    val sourceDayId: Long?,
    val locationId: Long?,
    val startedAt: Long,
    val endedAt: Long?,
    /** Set while paused. */
    val pausedAt: Long?,
    /** Total time spent paused before [pausedAt]. */
    val pausedMillis: Long,
    /** Deadline of the running rest timer; remaining time is always recomputed from it. */
    val restEndsAt: Long?,
    val restTotalSeconds: Int?,
    val notes: String,
    val exercises: List<SessionExercise>,
)

data class SessionExercise(
    val id: Long,
    val position: Int,
    /** The catalogue exercise the plan asked for; null when added during the workout. */
    val plannedExerciseId: String?,
    /** The exercise actually performed (differs after a replacement). */
    val exerciseId: String,
    val exerciseName: String,
    val targets: ExerciseTargets,
    val skipped: Boolean,
    val sets: List<WorkoutSet>,
)

/** [actualReps] holds seconds when the exercise is measured in seconds. Weight is in kg. */
data class WorkoutSet(
    val id: Long,
    val setNumber: Int,
    val status: SetStatus,
    val actualReps: Int?,
    val actualWeightKg: Double?,
    val rpe: Int?,
    val completedAt: Long?,
)

/** The completed sets of the most recent finished session that included an exercise. */
data class LastPerformance(
    val startedAt: Long,
    val measure: Measure,
    val sets: List<WorkoutSet>,
)
