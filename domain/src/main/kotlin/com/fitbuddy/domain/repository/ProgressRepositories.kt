package com.fitbuddy.domain.repository

import com.fitbuddy.domain.progress.ExerciseSession
import com.fitbuddy.domain.progress.Measurement
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.PersonalRecord
import com.fitbuddy.domain.progress.SessionStats
import com.fitbuddy.domain.progress.TrainedExercise
import kotlinx.coroutines.flow.Flow

/** Read-only view of finished workouts. Cancelled workouts never appear. */
interface HistoryRepository {
    /** Newest first. */
    fun observeCompletedSessions(): Flow<List<SessionStats>>

    /** Newest first; empty when the exercise was never done. */
    fun observeExerciseHistory(exerciseId: String): Flow<List<ExerciseSession>>

    /** Exercises with completed sets in workouts started at or after [since]. */
    fun observeTrainedExercises(since: Long): Flow<List<TrainedExercise>>

    /** Every record ever set, newest first. */
    fun observeRecords(): Flow<List<PersonalRecord>>

    fun observeSessionRecords(sessionId: Long): Flow<List<PersonalRecord>>
}

interface MeasurementRepository {
    /** Oldest first, so charts can use it directly. */
    fun observe(type: MeasurementType): Flow<List<Measurement>>

    /** The latest entry of each type. */
    fun observeLatest(): Flow<Map<MeasurementType, Measurement>>

    suspend fun add(type: MeasurementType, value: Double, measuredAt: Long): Long

    suspend fun delete(id: Long)
}
