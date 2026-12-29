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

    /** Adds [added] to gyms that have at least [fullCount] other items, meaning the user never removed anything. */
    @Query(
        """
        INSERT OR IGNORE INTO user_equipment (location_id, equipment_id)
        SELECT l.id, e.id FROM workout_location l CROSS JOIN equipment e
        WHERE l.type = 'GYM' AND e.id IN (:added) AND (
            SELECT COUNT(*) FROM user_equipment u WHERE u.location_id = l.id AND u.equipment_id NOT IN (:added)
        ) >= :fullCount
        """,
    )
    suspend fun addToFullyEquippedGyms(added: Set<String>, fullCount: Int)

    @Query("SELECT COUNT(*) FROM equipment")
    suspend fun equipmentCount(): Int
}
