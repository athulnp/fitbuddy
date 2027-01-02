package com.fitbuddy.data.repository

import com.fitbuddy.core.database.dao.ProgressDao
import com.fitbuddy.core.database.entity.HistorySetRow
import com.fitbuddy.core.database.entity.MeasurementEntity
import com.fitbuddy.core.database.entity.PersonalRecordEntity
import com.fitbuddy.domain.progress.ExerciseSession
import com.fitbuddy.domain.progress.Measurement
import com.fitbuddy.domain.progress.MeasurementRules
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.PersonalRecord
import com.fitbuddy.domain.progress.SessionStats
import com.fitbuddy.domain.progress.SetPerformance
import com.fitbuddy.domain.progress.TrainedExercise
import com.fitbuddy.domain.repository.HistoryRepository
import com.fitbuddy.domain.repository.MeasurementRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class RoomHistoryRepository(private val dao: ProgressDao) : HistoryRepository {

    override fun observeCompletedSessions(): Flow<List<SessionStats>> = dao.observeCompletedSessions().map { rows ->
        rows.map { row ->
            SessionStats(
                sessionId = row.id,
                startedAt = row.startedAt,
                durationMillis = ((row.endedAt ?: row.startedAt) - row.startedAt - row.pausedMillis).coerceAtLeast(0),
                title = listOfNotNull(row.planName, row.dayName).joinToString(" · ").ifEmpty { null },
                completedSets = row.completedSets,
                exercises = row.exercises,
                volumeKg = row.volume,
            )
        }
    }.flowOn(Dispatchers.Default)

    override fun observeExerciseHistory(exerciseId: String): Flow<List<ExerciseSession>> =
        dao.observeExerciseSets(exerciseId).map(::group).flowOn(Dispatchers.Default)

    override fun observeTrainedExercises(since: Long): Flow<List<TrainedExercise>> =
        dao.observeTrainedExercises(since).map { rows -> rows.map { TrainedExercise(it.exerciseId, it.startedAt, it.sets) } }

    override fun observeRecords(): Flow<List<PersonalRecord>> = dao.observeRecords().map { it.map(PersonalRecordEntity::toDomain) }

    override fun observeSessionRecords(sessionId: Long): Flow<List<PersonalRecord>> =
        dao.observeSessionRecords(sessionId).map { it.map(PersonalRecordEntity::toDomain) }

    companion object {
        /** Rows arrive newest workout first; groups keep that order. */
        fun group(rows: List<HistorySetRow>): List<ExerciseSession> =
            rows.groupBy { it.sessionId }.map { (sessionId, sets) ->
                ExerciseSession(sessionId, sets.first().startedAt, sets.first().exerciseName, sets.map { it.toPerformance() })
            }
    }
}

internal fun HistorySetRow.toPerformance() = SetPerformance(actualReps ?: 0, actualWeightKg, measure)

private fun PersonalRecordEntity.toDomain() = PersonalRecord(id, exerciseId, exerciseName, type, value, sessionId, achievedAt)

class RoomMeasurementRepository(private val dao: ProgressDao) : MeasurementRepository {

    override fun observe(type: MeasurementType): Flow<List<Measurement>> = dao.observeMeasurements(type).map { it.map(MeasurementEntity::toDomain) }

    override fun observeLatest(): Flow<Map<MeasurementType, Measurement>> =
        dao.observeLatestMeasurements().map { rows -> rows.map(MeasurementEntity::toDomain).associateBy { it.type } }

    override suspend fun add(type: MeasurementType, value: Double, measuredAt: Long): Long {
        require(MeasurementRules.isValid(type, value)) { "$value is not a plausible $type" }
        return dao.insertMeasurement(MeasurementEntity(type = type, value = value, measuredAt = measuredAt))
    }

    override suspend fun delete(id: Long) = dao.deleteMeasurement(id)
}

private fun MeasurementEntity.toDomain() = Measurement(id, type, value, measuredAt)
