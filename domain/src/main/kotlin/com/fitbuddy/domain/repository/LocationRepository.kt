package com.fitbuddy.domain.repository

import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.WorkoutLocation
import kotlinx.coroutines.flow.Flow

interface LocationRepository {
    fun observeEquipmentCatalog(): Flow<List<Equipment>>

    fun observeLocations(): Flow<List<WorkoutLocation>>

    fun observeLocation(id: Long): Flow<WorkoutLocation?>

    suspend fun addLocation(location: NewLocation): Long

    suspend fun renameLocation(id: Long, name: String)

    /** Adds or removes one item; per-item writes keep rapid toggles from overwriting each other. */
    suspend fun setEquipmentAvailable(id: Long, equipmentId: String, available: Boolean)

    suspend fun deleteLocation(id: Long)
}
