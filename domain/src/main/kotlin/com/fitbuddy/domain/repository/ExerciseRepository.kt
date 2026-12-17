package com.fitbuddy.domain.repository

import com.fitbuddy.domain.model.Exercise
import kotlinx.coroutines.flow.Flow

interface ExerciseRepository {
    /** The whole catalogue, sorted by name. */
    fun observeExercises(): Flow<List<Exercise>>
}
