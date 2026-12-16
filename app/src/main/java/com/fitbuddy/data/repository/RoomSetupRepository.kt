package com.fitbuddy.data.repository

import androidx.room.withTransaction
import com.fitbuddy.core.database.CatalogSeeder
import com.fitbuddy.core.database.FitBuddyDatabase
import com.fitbuddy.core.database.entity.WorkoutLocationEntity
import com.fitbuddy.data.mapper.toEntity
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.repository.SetupRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository

class RoomSetupRepository(
    private val database: FitBuddyDatabase,
    private val seeder: CatalogSeeder,
    private val preferences: UserPreferencesRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : SetupRepository {

    override suspend fun completeSetup(profile: UserProfile, locations: List<NewLocation>) {
        seeder.ensureSeeded()
        val now = clock()
        database.withTransaction {
            database.userProfileDao().saveWithGoals(profile.toEntity(), profile.goals.map { it.name })
            val locationDao = database.locationDao()
            // Replacing (not appending) makes a retried setup safe after an interruption.
            locationDao.deleteAll()
            locations.forEachIndexed { index, location ->
                locationDao.insertWithEquipment(
                    // Offset keeps the chosen order stable when sorted by creation time.
                    WorkoutLocationEntity(type = location.type, name = location.name.trim(), createdAt = now + index),
                    location.equipmentIds,
                )
            }
        }
        // Set last: if the process dies before this, onboarding simply shows again.
        preferences.setOnboardingCompleted(true)
    }
}
