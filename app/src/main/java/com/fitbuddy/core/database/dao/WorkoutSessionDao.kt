package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.fitbuddy.core.database.entity.WorkoutSessionEntity
import com.fitbuddy.core.database.entity.WorkoutSessionExerciseEntity
import com.fitbuddy.core.database.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSessionDao {

    @Query("SELECT id FROM workout_session WHERE state IN ('IN_PROGRESS', 'PAUSED') ORDER BY started_at DESC LIMIT 1")
    fun observeActiveId(): Flow<Long?>

    @Query("SELECT id FROM workout_session WHERE state IN ('IN_PROGRESS', 'PAUSED') ORDER BY started_at DESC LIMIT 1")
    suspend fun activeId(): Long?

    @Query("SELECT * FROM workout_session WHERE id = :id")
    fun observeSession(id: Long): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_session_exercise WHERE session_id = :sessionId ORDER BY position, id")
    fun observeExercises(sessionId: Long): Flow<List<WorkoutSessionExerciseEntity>>

    @Query(
        "SELECT s.* FROM workout_set s JOIN workout_session_exercise e ON s.session_exercise_id = e.id " +
            "WHERE e.session_id = :sessionId ORDER BY s.set_number, s.id",
    )
    fun observeSets(sessionId: Long): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_session WHERE id = :id")
    suspend fun session(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_session_exercise WHERE id = :id")
    suspend fun exercise(id: Long): WorkoutSessionExerciseEntity?

    @Query("SELECT * FROM workout_session_exercise WHERE session_id = :sessionId ORDER BY position, id")
    suspend fun exercisesOf(sessionId: Long): List<WorkoutSessionExerciseEntity>

    @Query("SELECT * FROM workout_set WHERE id = :id")
    suspend fun set(id: Long): WorkoutSetEntity?

    @Query("SELECT * FROM workout_set WHERE session_exercise_id = :sessionExerciseId ORDER BY set_number, id")
    suspend fun setsOf(sessionExerciseId: Long): List<WorkoutSetEntity>

    @Query(
        "SELECT COUNT(*) FROM workout_set s JOIN workout_session_exercise e ON s.session_exercise_id = e.id " +
            "WHERE e.session_id = :sessionId AND e.skipped = 0 AND s.status = 'PLANNED'",
    )
    suspend fun plannedSetCount(sessionId: Long): Int

    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert
    suspend fun insertExercise(exercise: WorkoutSessionExerciseEntity): Long

    @Insert
    suspend fun insertSets(sets: List<WorkoutSetEntity>): List<Long>

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Update
    suspend fun updateExercise(exercise: WorkoutSessionExerciseEntity)

    @Update
    suspend fun updateSet(set: WorkoutSetEntity)

    @Update
    suspend fun updateSets(sets: List<WorkoutSetEntity>)

    @Query("DELETE FROM workout_set WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query("UPDATE workout_session_exercise SET position = position + 1 WHERE session_id = :sessionId AND position > :after")
    suspend fun shiftPositionsAfter(sessionId: Long, after: Int)

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM workout_session_exercise WHERE session_id = :sessionId")
    suspend fun nextPosition(sessionId: Long): Int

    /** The latest finished session's entry for this exercise that has at least one completed set. */
    @Query(
        "SELECT e.* FROM workout_session_exercise e JOIN workout_session s ON e.session_id = s.id " +
            "WHERE e.exercise_id = :exerciseId AND s.state = 'COMPLETED' AND s.id != :excludingSessionId " +
            "AND EXISTS (SELECT 1 FROM workout_set ws WHERE ws.session_exercise_id = e.id AND ws.status = 'COMPLETED') " +
            "ORDER BY s.started_at DESC, e.position DESC LIMIT 1",
    )
    suspend fun lastPerformed(exerciseId: String, excludingSessionId: Long): WorkoutSessionExerciseEntity?
}
