package com.fitbuddy.testing

import com.fitbuddy.domain.progress.ExerciseSession
import com.fitbuddy.domain.progress.Measurement
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.PersonalRecord
import com.fitbuddy.domain.progress.SessionStats
import com.fitbuddy.domain.progress.TrainedExercise
import com.fitbuddy.domain.repository.HistoryRepository
import com.fitbuddy.domain.repository.MeasurementRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeHistoryRepository : HistoryRepository {
    val sessions = MutableStateFlow<List<SessionStats>>(emptyList())
    val exerciseHistory = MutableStateFlow<Map<String, List<ExerciseSession>>>(emptyMap())
    val records = MutableStateFlow<List<PersonalRecord>>(emptyList())

    val trained = MutableStateFlow<List<TrainedExercise>>(emptyList())

    override fun observeTrainedExercises(since: Long): Flow<List<TrainedExercise>> = trained.map { list -> list.filter { it.startedAt >= since } }
    override fun observeCompletedSessions(): Flow<List<SessionStats>> = sessions
    override fun observeExerciseHistory(exerciseId: String): Flow<List<ExerciseSession>> = exerciseHistory.map { it[exerciseId].orEmpty() }
    override fun observeRecords(): Flow<List<PersonalRecord>> = records
    override fun observeSessionRecords(sessionId: Long): Flow<List<PersonalRecord>> = records.map { list -> list.filter { it.sessionId == sessionId } }
}

class FakeMeasurementRepository : MeasurementRepository {
    val entries = MutableStateFlow<List<Measurement>>(emptyList())
    private var nextId = 1L

    override fun observe(type: MeasurementType): Flow<List<Measurement>> = entries.map { list -> list.filter { it.type == type }.sortedBy { it.measuredAt } }
    override fun observeLatest(): Flow<Map<MeasurementType, Measurement>> =
        entries.map { list -> list.groupBy { it.type }.mapValues { (_, values) -> values.maxBy { it.measuredAt } } }

    override suspend fun add(type: MeasurementType, value: Double, measuredAt: Long): Long {
        val id = nextId++
        entries.update { it + Measurement(id, type, value, measuredAt) }
        return id
    }

    override suspend fun delete(id: Long) = entries.update { list -> list.filterNot { it.id == id } }
}
