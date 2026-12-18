package com.fitbuddy.domain.session

import com.fitbuddy.domain.model.LastPerformance
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SessionExercise
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.model.WorkoutSet

enum class SessionAction { PAUSE, RESUME, RECORD_SET, EDIT, FINISH, CANCEL }

/**
 * The session state machine. Repositories apply these transitions and persist the
 * result, so the rules live in one tested place.
 */
object SessionStateMachine {

    fun allows(state: SessionState, action: SessionAction): Boolean = when (state) {
        SessionState.IN_PROGRESS -> action != SessionAction.RESUME
        // While paused, sets can be corrected but no new set is recorded.
        SessionState.PAUSED -> action in setOf(SessionAction.RESUME, SessionAction.EDIT, SessionAction.FINISH, SessionAction.CANCEL)
        SessionState.COMPLETED, SessionState.CANCELLED -> false
    }

    fun pause(session: WorkoutSession, now: Long): WorkoutSession {
        require(allows(session.state, SessionAction.PAUSE)) { "Cannot pause a ${session.state} session" }
        return session.copy(state = SessionState.PAUSED, pausedAt = now)
    }

    /** The pause is added to the paused total, and a running rest deadline moves by the same amount. */
    fun resume(session: WorkoutSession, now: Long): WorkoutSession {
        require(allows(session.state, SessionAction.RESUME)) { "Cannot resume a ${session.state} session" }
        val pause = (now - (session.pausedAt ?: now)).coerceAtLeast(0)
        return session.copy(
            state = SessionState.IN_PROGRESS,
            pausedAt = null,
            pausedMillis = session.pausedMillis + pause,
            restEndsAt = session.restEndsAt?.plus(pause),
        )
    }

    fun finish(session: WorkoutSession, now: Long): WorkoutSession = end(session, now, SessionState.COMPLETED)

    fun cancel(session: WorkoutSession, now: Long): WorkoutSession = end(session, now, SessionState.CANCELLED)

    private fun end(session: WorkoutSession, now: Long, state: SessionState): WorkoutSession {
        val action = if (state == SessionState.COMPLETED) SessionAction.FINISH else SessionAction.CANCEL
        require(allows(session.state, action)) { "Cannot end a ${session.state} session" }
        val running = if (session.state == SessionState.PAUSED) resume(session, now) else session
        return running.copy(state = state, endedAt = now, restEndsAt = null, restTotalSeconds = null)
    }
}

/** Times derived from stored timestamps, so they are right after backgrounding or a restart. */
object SessionClock {

    /** Workout time so far, excluding pauses. */
    fun elapsedMillis(session: WorkoutSession, now: Long): Long {
        val end = session.endedAt ?: session.pausedAt ?: now
        return (end - session.startedAt - session.pausedMillis).coerceAtLeast(0)
    }

    /** Rest left; frozen while paused, zero when no timer is running. */
    fun restRemainingMillis(session: WorkoutSession, now: Long): Long {
        val end = session.restEndsAt ?: return 0
        return (end - (session.pausedAt ?: now)).coerceAtLeast(0)
    }
}

data class SessionProgress(val completedSets: Int, val totalSets: Int) {
    val fraction: Float get() = if (totalSets == 0) 0f else completedSets.toFloat() / totalSets
}

data class SessionSummary(
    val durationMillis: Long,
    val completedExercises: Int,
    val completedSets: Int,
    val totalReps: Int,
    val totalSeconds: Int,
    /** Only sets with reps and a weight entered count; bodyweight and timed sets do not. */
    val volumeKg: Double,
)

/** Reasonable starting values for the set the user is about to record. */
data class SetEntry(val amount: Int, val weightKg: Double?)

object SessionMath {

    private val SessionExercise.completed get() = sets.filter { it.status == SetStatus.COMPLETED }

    /** Skipped exercises only count the sets that were done before skipping. */
    fun progress(session: WorkoutSession) = SessionProgress(
        completedSets = session.exercises.sumOf { it.completed.size },
        totalSets = session.exercises.sumOf { exercise -> if (exercise.skipped) exercise.completed.size else exercise.sets.size },
    )

    /** First exercise that still has sets to do, or the last one when everything is done. */
    fun currentExerciseIndex(session: WorkoutSession): Int {
        val next = session.exercises.indexOfFirst { exercise -> !exercise.skipped && exercise.sets.any { it.status == SetStatus.PLANNED } }
        return if (next >= 0) next else session.exercises.lastIndex.coerceAtLeast(0)
    }

    fun summarize(session: WorkoutSession, now: Long): SessionSummary {
        var reps = 0
        var seconds = 0
        var volume = 0.0
        session.exercises.forEach { exercise ->
            exercise.completed.forEach { set ->
                val amount = set.actualReps ?: 0
                if (exercise.targets.measure == Measure.SECONDS) {
                    seconds += amount
                } else {
                    reps += amount
                    volume += amount * (set.actualWeightKg ?: 0.0)
                }
            }
        }
        return SessionSummary(
            durationMillis = SessionClock.elapsedMillis(session, now),
            completedExercises = session.exercises.count { it.completed.isNotEmpty() },
            completedSets = session.exercises.sumOf { it.completed.size },
            totalReps = reps,
            totalSeconds = seconds,
            volumeKg = volume,
        )
    }

    /**
     * Prefill from the previous set done in this workout, then the same set last time,
     * then the plan's targets. A completed set being corrected keeps its own values.
     */
    fun defaultEntry(exercise: SessionExercise, set: WorkoutSet, lastTime: LastPerformance?): SetEntry {
        if (set.status == SetStatus.COMPLETED) {
            return SetEntry(set.actualReps ?: exercise.targets.repsMax, set.actualWeightKg)
        }
        val earlier = exercise.completed.filter { it.setNumber < set.setNumber }.maxByOrNull { it.setNumber }
            ?: exercise.completed.maxByOrNull { it.setNumber }
        if (earlier != null) return SetEntry(earlier.actualReps ?: exercise.targets.repsMax, earlier.actualWeightKg)
        val previous = lastTime?.takeIf { it.measure == exercise.targets.measure }?.sets
            ?.let { sets -> sets.firstOrNull { it.setNumber == set.setNumber } ?: sets.lastOrNull() }
        if (previous != null) return SetEntry(previous.actualReps ?: exercise.targets.repsMax, previous.actualWeightKg)
        return SetEntry(exercise.targets.repsMax, exercise.targets.targetWeightKg)
    }
}
