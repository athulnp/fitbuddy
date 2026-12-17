package com.fitbuddy.data.repository

import com.fitbuddy.core.database.ExerciseSeeder
import com.fitbuddy.core.database.dao.ExerciseDao
import com.fitbuddy.data.mapper.toDomain
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.repository.ExerciseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

class RoomExerciseRepository(
    private val dao: ExerciseDao,
    private val seeder: ExerciseSeeder,
) : ExerciseRepository {

    override fun observeExercises(): Flow<List<Exercise>> =
        dao.observeAll()
            .onStart { seeder.ensureSeeded() }
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)
}
