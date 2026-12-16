package com.fitbuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.core.database.entity.WorkoutLocationEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LocationDao {
    @Query("SELECT * FROM workout_location ORDER BY created_at, id")
    abstract fun observeAll(): Flow<List<WorkoutLocationEntity>>

    @Query("SELECT * FROM workout_location WHERE id = :id")
    abstract fun observeById(id: Long): Flow<WorkoutLocationEntity?>

    @Query("SELECT * FROM user_equipment")
    abstract fun observeAllEquipment(): Flow<List<UserEquipmentEntity>>

    @Query("SELECT * FROM user_equipment WHERE location_id = :locationId")
    abstract fun observeEquipmentFor(locationId: Long): Flow<List<UserEquipmentEntity>>

    @Insert
    abstract suspend fun insert(location: WorkoutLocationEntity): Long

    @Query("UPDATE workout_location SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM workout_location WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM workout_location")
    abstract suspend fun deleteAll()

    @Insert
    abstract suspend fun insertEquipment(rows: List<UserEquipmentEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addEquipment(row: UserEquipmentEntity)

    @Query("DELETE FROM user_equipment WHERE location_id = :locationId AND equipment_id = :equipmentId")
    abstract suspend fun removeEquipment(locationId: Long, equipmentId: String)

    @Transaction
    open suspend fun insertWithEquipment(location: WorkoutLocationEntity, equipmentIds: Collection<String>): Long {
        val id = insert(location)
        insertEquipment(equipmentIds.map { UserEquipmentEntity(id, it) })
        return id
    }
}
