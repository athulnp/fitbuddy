package com.fitbuddy.data.repository

import com.fitbuddy.core.database.CatalogSeeder
import com.fitbuddy.core.database.dao.UserProfileDao
import com.fitbuddy.core.database.entity.UserProfileEntity
import com.fitbuddy.data.mapper.toDomain
import com.fitbuddy.data.mapper.toEntity
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class RoomUserProfileRepository(
    private val dao: UserProfileDao,
    private val seeder: CatalogSeeder,
) : UserProfileRepository {

    override fun observeProfile(): Flow<UserProfile?> = combine(
        dao.observeById(UserProfileEntity.SINGLE_PROFILE_ID),
        dao.observeGoalIds(UserProfileEntity.SINGLE_PROFILE_ID),
    ) { profile, goalIds -> profile?.toDomain(goalIds) }

    override suspend fun saveProfile(profile: UserProfile) {
        // Goal rows reference the seeded fitness_goal table.
        seeder.ensureSeeded()
        dao.saveWithGoals(profile.toEntity(), profile.goals.map { it.name })
    }
}
