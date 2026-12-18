package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.fitbuddy.core.database.entity.ExerciseAlternativeEntity
import com.fitbuddy.core.database.entity.ExerciseEntity
import com.fitbuddy.core.database.entity.ExerciseEquipmentEntity
import com.fitbuddy.core.database.entity.ExerciseMuscleEntity
import com.fitbuddy.core.database.entity.ExerciseWithLinks
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Transaction
    @Query("SELECT * FROM exercise ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<ExerciseWithLinks>>

    @Upsert
    suspend fun upsertAll(exercises: List<ExerciseEntity>)

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun exercise(id: String): ExerciseEntity?

    @Query("SELECT COUNT(*) FROM exercise")
    suspend fun count(): Int

    // The join tables hold catalogue data only, so a re-seed replaces them wholesale.
    @Query("DELETE FROM exercise_muscle")
    suspend fun deleteAllMuscles()

    @Query("DELETE FROM exercise_equipment")
    suspend fun deleteAllEquipment()

    @Query("DELETE FROM exercise_alternative")
    suspend fun deleteAllAlternatives()

    @Insert
    suspend fun insertMuscles(links: List<ExerciseMuscleEntity>)

    @Insert
    suspend fun insertEquipment(links: List<ExerciseEquipmentEntity>)

    @Insert
    suspend fun insertAlternatives(links: List<ExerciseAlternativeEntity>)
}
