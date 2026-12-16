package com.fitbuddy.data.repository

import com.fitbuddy.core.database.CatalogSeeder
import com.fitbuddy.core.database.dao.CatalogDao
import com.fitbuddy.core.database.dao.LocationDao
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.core.database.entity.WorkoutLocationEntity
import com.fitbuddy.data.mapper.toDomain
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.repository.LocationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

class RoomLocationRepository(
    private val locationDao: LocationDao,
    private val catalogDao: CatalogDao,
    private val seeder: CatalogSeeder,
    private val clock: () -> Long = System::currentTimeMillis,
) : LocationRepository {

    override fun observeEquipmentCatalog(): Flow<List<Equipment>> =
        catalogDao.observeEquipment()
            .onStart { seeder.ensureSeeded() }
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeLocations(): Flow<List<WorkoutLocation>> = combine(
        locationDao.observeAll(),
        locationDao.observeAllEquipment(),
    ) { locations, equipment -> locations.map { it.toDomain(equipment) } }

    override fun observeLocation(id: Long): Flow<WorkoutLocation?> = combine(
        locationDao.observeById(id),
        locationDao.observeEquipmentFor(id),
    ) { location, equipment -> location?.toDomain(equipment) }

    override suspend fun addLocation(location: NewLocation): Long {
        seeder.ensureSeeded()
        return locationDao.insertWithEquipment(
            WorkoutLocationEntity(type = location.type, name = location.name.trim(), createdAt = clock()),
            location.equipmentIds,
        )
    }

    override suspend fun renameLocation(id: Long, name: String) = locationDao.rename(id, name.trim())

    override suspend fun setEquipmentAvailable(id: Long, equipmentId: String, available: Boolean) {
        seeder.ensureSeeded()
        if (available) {
            locationDao.addEquipment(UserEquipmentEntity(id, equipmentId))
        } else {
            locationDao.removeEquipment(id, equipmentId)
        }
    }

    override suspend fun deleteLocation(id: Long) = locationDao.delete(id)
}
