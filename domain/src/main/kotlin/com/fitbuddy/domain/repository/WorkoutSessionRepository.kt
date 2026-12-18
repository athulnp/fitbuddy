package com.fitbuddy.domain.repository

import com.fitbuddy.domain.model.LastPerformance
import com.fitbuddy.domain.model.WorkoutSession
import kotlinx.coroutines.flow.Flow

/**
 * Every call is persisted before it returns, so a workout survives the app being
 * closed or killed at any point. At most one session is active at a time.
 */
interface WorkoutSessionRepository {
    /** The in-progress or paused session, if any. */
    fun observeActiveSession(): Flow<WorkoutSession?>

    fun observeSession(id: Long): Flow<WorkoutSession?>

    suspend fun activeSessionId(): Long?

    /** Copies the day's exercises and targets into a new session. Returns the active session instead if one exists. */
    suspend fun startFromDay(dayId: Long): Long

    /** An empty workout to add exercises to. Returns the active session instead if one exists. */
    suspend fun startEmpty(): Long

    suspend fun addExercise(sessionId: Long, exerciseId: String): Long

    /** Records or corrects a set. A newly completed set starts the rest timer when sets remain. */
    suspend fun completeSet(setId: Long, amount: Int, weightKg: Double?, rpe: Int?)

    suspend fun reopenSet(setId: Long)

    suspend fun addSet(sessionExerciseId: Long): Long

    /** Only sets that are not completed can be removed. */
    suspend fun removeSet(setId: Long)

    /**
     * Switches to another exercise. Completed sets stay with the original exercise;
     * the remaining sets move to the replacement.
     */
    suspend fun replaceExercise(sessionExerciseId: Long, newExerciseId: String)

    suspend fun setSkipped(sessionExerciseId: Long, skipped: Boolean)

    suspend fun pause(sessionId: Long)

    suspend fun resume(sessionId: Long)

    suspend fun skipRest(sessionId: Long)

    suspend fun extendRest(sessionId: Long, seconds: Int)

    suspend fun setNotes(sessionId: Long, notes: String)

    suspend fun finish(sessionId: Long)

    /** Ends the workout without counting it; its rows are kept as cancelled. */
    suspend fun cancel(sessionId: Long)

    suspend fun lastPerformance(exerciseId: String, excludingSessionId: Long): LastPerformance?
}
