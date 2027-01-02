package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.fitbuddy.core.database.entity.HistorySetRow
import com.fitbuddy.core.database.entity.MeasurementEntity
import com.fitbuddy.core.database.entity.PersonalRecordEntity
import com.fitbuddy.core.database.entity.SessionStatsRow
import com.fitbuddy.core.database.entity.TrainedExerciseRow
import com.fitbuddy.domain.progress.MeasurementType
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {

    @Query(
        """
        SELECT s.id, s.started_at, s.ended_at, s.paused_millis, s.plan_name, s.day_name,
            (SELECT COUNT(*) FROM workout_set ws JOIN workout_session_exercise e ON ws.session_exercise_id = e.id
                WHERE e.session_id = s.id AND ws.status = 'COMPLETED') AS completed_sets,
            (SELECT COUNT(*) FROM workout_session_exercise e WHERE e.session_id = s.id AND EXISTS
                (SELECT 1 FROM workout_set ws WHERE ws.session_exercise_id = e.id AND ws.status = 'COMPLETED')) AS exercises,
            (SELECT COALESCE(SUM(ws.actual_reps * ws.actual_weight_kg), 0) FROM workout_set ws
                JOIN workout_session_exercise e ON ws.session_exercise_id = e.id
                WHERE e.session_id = s.id AND ws.status = 'COMPLETED' AND e.measure = 'REPS'
                AND ws.actual_weight_kg IS NOT NULL) AS volume
        FROM workout_session s WHERE s.state = 'COMPLETED' ORDER BY s.started_at DESC
        """,
    )
    fun observeCompletedSessions(): Flow<List<SessionStatsRow>>

    @Query(
        """
        SELECT s.id AS session_id, s.started_at, e.exercise_name, e.measure, ws.actual_reps, ws.actual_weight_kg
        FROM workout_set ws
        JOIN workout_session_exercise e ON ws.session_exercise_id = e.id
        JOIN workout_session s ON e.session_id = s.id
        WHERE e.exercise_id = :exerciseId AND s.state = 'COMPLETED' AND ws.status = 'COMPLETED'
        ORDER BY s.started_at DESC, e.position, ws.set_number
        """,
    )
    fun observeExerciseSets(exerciseId: String): Flow<List<HistorySetRow>>

    @Query(
        """
        SELECT e.exercise_id, s.started_at, COUNT(*) AS sets
        FROM workout_set ws
        JOIN workout_session_exercise e ON ws.session_exercise_id = e.id
        JOIN workout_session s ON e.session_id = s.id
        WHERE s.state = 'COMPLETED' AND ws.status = 'COMPLETED' AND s.started_at >= :since
        GROUP BY e.id
        """,
    )
    fun observeTrainedExercises(since: Long): Flow<List<TrainedExerciseRow>>

    /** Completed sets of [exerciseId] from finished workouts that started before [before]. */
    @Query(
        """
        SELECT s.id AS session_id, s.started_at, e.exercise_name, e.measure, ws.actual_reps, ws.actual_weight_kg
        FROM workout_set ws
        JOIN workout_session_exercise e ON ws.session_exercise_id = e.id
        JOIN workout_session s ON e.session_id = s.id
        WHERE e.exercise_id = :exerciseId AND s.state = 'COMPLETED' AND ws.status = 'COMPLETED'
            AND s.id != :excludingSessionId AND s.started_at < :before
        """,
    )
    suspend fun setsBefore(exerciseId: String, excludingSessionId: Long, before: Long): List<HistorySetRow>

    @Query("SELECT * FROM personal_record ORDER BY achieved_at DESC, id DESC")
    fun observeRecords(): Flow<List<PersonalRecordEntity>>

    @Query("SELECT * FROM personal_record WHERE session_id = :sessionId ORDER BY id")
    fun observeSessionRecords(sessionId: Long): Flow<List<PersonalRecordEntity>>

    @Insert
    suspend fun insertRecords(records: List<PersonalRecordEntity>)

    @Query("SELECT * FROM progress_measurement WHERE type = :type ORDER BY measured_at, id")
    fun observeMeasurements(type: MeasurementType): Flow<List<MeasurementEntity>>

    @Query(
        """
        SELECT m.* FROM progress_measurement m
        WHERE m.id = (SELECT m2.id FROM progress_measurement m2 WHERE m2.type = m.type ORDER BY m2.measured_at DESC, m2.id DESC LIMIT 1)
        """,
    )
    fun observeLatestMeasurements(): Flow<List<MeasurementEntity>>

    @Insert
    suspend fun insertMeasurement(measurement: MeasurementEntity): Long

    @Query("DELETE FROM progress_measurement WHERE id = :id")
    suspend fun deleteMeasurement(id: Long)
}
