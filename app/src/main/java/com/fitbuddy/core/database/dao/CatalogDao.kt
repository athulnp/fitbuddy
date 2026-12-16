package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.fitbuddy.core.database.entity.EquipmentEntity
import com.fitbuddy.core.database.entity.FitnessGoalEntity
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    @Query("SELECT * FROM equipment ORDER BY sort_order")
    fun observeEquipment(): Flow<List<EquipmentEntity>>

    @Upsert
    suspend fun upsertEquipment(equipment: List<EquipmentEntity>)

    @Upsert
    suspend fun upsertGoals(goals: List<FitnessGoalEntity>)

    @Query("SELECT version FROM seed_metadata WHERE `key` = :key")
    suspend fun seedVersion(key: String): Int?

    @Upsert
    suspend fun setSeedVersion(metadata: SeedMetadataEntity)

    @Query("SELECT COUNT(*) FROM equipment")
    suspend fun equipmentCount(): Int
}
